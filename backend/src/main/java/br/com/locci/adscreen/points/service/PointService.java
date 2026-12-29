package br.com.locci.adscreen.points.service;

import br.com.locci.adscreen.audit.AuditKind;
import br.com.locci.adscreen.audit.AuditTrail;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.points.entity.OrganizationPricing;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.repository.OrganizationPricingRepository;
import br.com.locci.adscreen.points.repository.PointPricingRepository;
import br.com.locci.adscreen.points.repository.PointRequestRepository;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.repository.ScreenTermRepository;
import br.com.locci.adscreen.user.entity.OrganizationUser;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.user.repository.OrganizationUserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

/** Pontos: o estabelecimento contrata sozinho. As mudanças seguram a linha da organização. */
@Service
@Transactional
public class PointService {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    /** Quanto vale uma TV quando ninguém escolhe o tempo. */
    public static final int STANDARD_MONTHS = 1;

    private final PointPricingRepository pricingRepository;
    private final OrganizationPricingRepository ownPricingRepository;
    private final PointRequestRepository requestRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationUserRepository organizationUserRepository;
    private final ScreenTermRepository termRepository;
    private final AuditTrail audit;

    public PointService(
            PointPricingRepository pricingRepository,
            OrganizationPricingRepository ownPricingRepository,
            PointRequestRepository requestRepository,
            OrganizationRepository organizationRepository,
            OrganizationUserRepository organizationUserRepository,
            ScreenTermRepository termRepository,
            AuditTrail audit
    ) {
        this.audit = audit;
        this.pricingRepository = pricingRepository;
        this.ownPricingRepository = ownPricingRepository;
        this.requestRepository = requestRepository;
        this.organizationRepository = organizationRepository;
        this.organizationUserRepository = organizationUserRepository;
        this.termRepository = termRepository;
    }

    @Transactional(readOnly = true)
    public PointPricing pricing() {
        return pricingRepository.findById(PointPricing.ID).orElseThrow();
    }

    public void changePricing(Integer monthlyCents, int discountEvery, int discountPercent, PeriodDiscounts periods) {
        pricing().change(monthlyCents, discountEvery, discountPercent, periods);
    }

    /** O preço que este estabelecimento paga. */
    @Transactional(readOnly = true)
    public PointPricing pricingFor(UUID organizationId) {
        PointPricing standard = pricing();
        return ownPricing(organizationId).map(standard::with).orElse(standard);
    }

    /** Quando vence o que for contratado hoje: o mesmo dia do mês, depois do tempo pago. */
    public static LocalDate paidUntil(int months) {
        return LocalDate.now(BRASILIA).plusMonths(months);
    }

    /** Vazio quando o estabelecimento segue o padrão em tudo. */
    @Transactional(readOnly = true)
    public Optional<OrganizationPricing> ownPricing(UUID organizationId) {
        return ownPricingRepository.findById(organizationId);
    }

    @Transactional(readOnly = true)
    public List<OrganizationPricing> allOwnPricing() {
        return ownPricingRepository.findAll();
    }

    /** Combina um preço só com este estabelecimento. O que vier nulo segue o padrão. */
    public void changeOwnPricing(UUID organizationId, Integer monthlyCents, Integer discountEvery, Integer discountPercent, PeriodDiscounts periods) {
        lock(organizationId);
        if (monthlyCents == null && discountEvery == null && discountPercent == null && periods.isUnset()) {
            if (ownPricingRepository.existsById(organizationId)) {
                ownPricingRepository.deleteAllByIdInBatch(List.of(organizationId));
                audit.record(AuditKind.MONEY, organizationId, "Voltou a organização ao preço padrão", null, null);
            }
            return;
        }
        OrganizationPricing own = ownPricing(organizationId).orElseGet(() -> new OrganizationPricing(organizationId));
        own.change(monthlyCents, discountEvery, discountPercent, periods);
        pricing().with(own); // recusa valores fora do limite
        ownPricingRepository.save(own);
    }

    /** Contrata mais TVs, que valem na hora. Recebe quantas a pessoa via na página: assim um clique repetido não contrata em dobro. */
    public PointRequest contract(UUID organizationId, int seenPoints, int quantity, Integer months) {
        PointRequest request = order(organizationId, seenPoints, quantity, months);
        deliver(request, quantity, List.of());
        return request;
    }

    /** Contrata em nome de uma pessoa. */
    public PointRequest contract(UUID organizationId, String buyerEmail, int seenPoints, int quantity, Integer months) {
        PointRequest request = order(organizationId, buyerEmail, seenPoints, quantity, months);
        deliver(request, quantity, List.of());
        return request;
    }

    /** O pedido de uma pessoa, ainda por pagar. quantity conta as TVs novas e as renovadas. Quem tem limite por mês não passa dele. */
    public PointRequest order(UUID organizationId, String buyerEmail, int seenPoints, int quantity, Integer months) {
        lock(organizationId);
        OrganizationUser buyer = organizationUserRepository.findByUserEmailFetchOrganization(buyerEmail).stream()
                .filter(link -> link.getId().getOrganizationId().equals(organizationId))
                .filter(link -> link.access().can(Permission.POINTS)).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Peça a um administrador para contratar TVs."));
        UUID buyerId = buyer.getId().getUserId();
        PointPricing pricing = pricingFor(organizationId);
        Integer limit = buyer.access().monthlyLimitCents();
        if (limit != null && pricing.getMonthlyCents() != null) {
            long cost = price(pricing, quantity, months);
            long used = requestRepository.spentBy(organizationId, buyerId,
                    LocalDate.now(BRASILIA).withDayOfMonth(1).atStartOfDay(BRASILIA).toInstant(), Instant.now());
            if (used + cost > limit) {
                throw new IllegalArgumentException("Seu limite é de " + Money.format(limit) + " por mês. Você já usou "
                        + Money.format(used) + " e isso custa " + Money.format(cost) + ". Peça a um administrador.");
            }
        }
        PointRequest request = order(organizationId, seenPoints, quantity, months);
        request.requestedBy(buyerId);
        return request;
    }

    /** Sem preço definido, as TVs valem por um mês. */
    private PointRequest order(UUID organizationId, int seenPoints, int quantity, Integer months) {
        Organization organization = lock(organizationId);
        int current = organization.getScreenLimit();
        if (current != seenPoints) {
            throw new IllegalArgumentException("Suas TVs mudaram para " + current + ". Confira antes de contratar mais.");
        }
        PointPricing pricing = pricingFor(organizationId);
        boolean priced = pricing.getMonthlyCents() != null;
        return requestRepository.save(PointRequest.create(organization, quantity,
                priced ? price(pricing, quantity, months) : null, priced ? months : STANDARD_MONTHS));
    }

    /** O pedido foi pago: entram as vagas novas, e as outras TVs ganham o tempo contratado. */
    void deliver(PointRequest request, int added, List<ScreenTerm> renewed) {
        Organization organization = lock(request.getOrganization().getId());
        if (added > 0) {
            organization.changeScreenLimit(organization.getScreenLimit() + added);
        }
        termRepository.grant(organization.getId(), added, request.getMonths());
        renewed.forEach(term -> term.renew(request.getMonths()));
        request.renewing(renewed.size());
        request.approve();
    }

    static long price(PointPricing pricing, int quantity, Integer months) {
        if (months == null) {
            throw new IllegalArgumentException("Escolha por quanto tempo.");
        }
        return pricing.priceFor(quantity, months).total();
    }

    private Organization lock(UUID organizationId) {
        return organizationRepository.findForUpdate(organizationId)
                .orElseThrow(() -> new NoSuchElementException("Organização não encontrada."));
    }
}
