package br.com.locci.adscreen.points.service;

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

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/** Pontos: o estabelecimento contrata sozinho. As mudanças seguram a linha da organização. */
@Service
@Transactional
public class PointService {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private final PointPricingRepository pricingRepository;
    private final OrganizationPricingRepository ownPricingRepository;
    private final PointRequestRepository requestRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationUserRepository organizationUserRepository;
    private final ScreenTermRepository termRepository;

    public PointService(
            PointPricingRepository pricingRepository,
            OrganizationPricingRepository ownPricingRepository,
            PointRequestRepository requestRepository,
            OrganizationRepository organizationRepository,
            OrganizationUserRepository organizationUserRepository,
            ScreenTermRepository termRepository
    ) {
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
            ownPricingRepository.deleteAllByIdInBatch(List.of(organizationId));
            return;
        }
        OrganizationPricing own = ownPricing(organizationId).orElseGet(() -> new OrganizationPricing(organizationId));
        own.change(monthlyCents, discountEvery, discountPercent, periods);
        pricing().with(own); // recusa valores fora do limite
        ownPricingRepository.save(own);
    }

    /**
     * Contrata mais TVs, pagas à vista por um tempo, que valem na hora. Sem preço definido, não há tempo nem vencimento.
     * Recebe quantas a pessoa via na página: assim um clique repetido não contrata em dobro.
     */
    public PointRequest contract(UUID organizationId, int seenPoints, int quantity, Integer months) {
        return contract(organizationId, seenPoints, quantity, months, List.of());
    }

    /** quantity: as TVs a mais. renewed: as que a organização já tem e paga junto. */
    private PointRequest contract(UUID organizationId, int seenPoints, int quantity, Integer months, List<ScreenTerm> renewed) {
        Organization organization = lock(organizationId);
        int current = organization.getScreenLimit();
        if (current != seenPoints) {
            throw new IllegalArgumentException("Suas TVs mudaram para " + current + ". Confira antes de contratar mais.");
        }
        PointPricing pricing = pricingFor(organizationId);
        boolean priced = pricing.getMonthlyCents() != null;
        int total = quantity + renewed.size();
        PointRequest request = PointRequest.create(organization, total,
                priced ? price(pricing, total, months) : null, priced ? months : null);
        request.renewing(renewed.size());
        if (quantity > 0) {
            organization.changeScreenLimit(current + quantity);
        }
        if (priced) {
            termRepository.saveAll(Stream.generate(() -> new ScreenTerm(organizationId, months)).limit(quantity).toList());
            renewed.forEach(term -> term.renew(months));
        } else {
            termRepository.deleteAll(renewed);
        }
        return requestRepository.save(request);
    }

    static long price(PointPricing pricing, int quantity, Integer months) {
        if (months == null) {
            throw new IllegalArgumentException("Escolha por quanto tempo.");
        }
        return pricing.priceFor(quantity, months).total();
    }

    /** Contrata em nome de uma pessoa. Quem tem limite por mês não passa dele. */
    public PointRequest contract(UUID organizationId, String buyerEmail, int seenPoints, int quantity, Integer months) {
        return contract(organizationId, buyerEmail, seenPoints, quantity, months, List.of());
    }

    public PointRequest contract(UUID organizationId, String buyerEmail, int seenPoints, int quantity, Integer months, List<ScreenTerm> renewed) {
        lock(organizationId);
        OrganizationUser buyer = organizationUserRepository.findByUserEmailFetchOrganization(buyerEmail).stream()
                .filter(link -> link.getId().getOrganizationId().equals(organizationId))
                .filter(link -> link.access().can(Permission.POINTS)).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Peça a um administrador para contratar TVs."));
        UUID buyerId = buyer.getId().getUserId();
        PointPricing pricing = pricingFor(organizationId);
        Integer limit = buyer.access().monthlyLimitCents();
        if (limit != null && pricing.getMonthlyCents() != null) {
            long cost = price(pricing, quantity + renewed.size(), months);
            long used = requestRepository.spentBy(organizationId, buyerId,
                    LocalDate.now(BRASILIA).withDayOfMonth(1).atStartOfDay(BRASILIA).toInstant());
            if (used + cost > limit) {
                throw new IllegalArgumentException("Seu limite é de " + Money.format(limit) + " por mês. Você já usou "
                        + Money.format(used) + " e isso custa " + Money.format(cost) + ". Peça a um administrador.");
            }
        }
        PointRequest request = contract(organizationId, seenPoints, quantity, months, renewed);
        request.requestedBy(buyerId);
        return request;
    }

    private Organization lock(UUID organizationId) {
        return organizationRepository.findForUpdate(organizationId)
                .orElseThrow(() -> new NoSuchElementException("Estabelecimento não encontrado."));
    }

    @Transactional(readOnly = true)
    public List<PointRequest> latest() {
        return requestRepository.findTop20ByOrderByCreatedAtDesc();
    }
}
