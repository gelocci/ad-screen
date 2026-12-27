package br.com.locci.adscreen.points.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.points.entity.OrganizationPricing;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.repository.OrganizationPricingRepository;
import br.com.locci.adscreen.points.repository.PointPricingRepository;
import br.com.locci.adscreen.points.repository.PointRequestRepository;
import br.com.locci.adscreen.user.entity.OrganizationUser;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.user.repository.OrganizationUserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

/** Pontos: o estabelecimento contrata sozinho. As mudanças seguram a linha da organização. */
@Service
@Transactional
public class PointService {

    private final PointPricingRepository pricingRepository;
    private final OrganizationPricingRepository ownPricingRepository;
    private final PointRequestRepository requestRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationUserRepository organizationUserRepository;

    public PointService(
            PointPricingRepository pricingRepository,
            OrganizationPricingRepository ownPricingRepository,
            PointRequestRepository requestRepository,
            OrganizationRepository organizationRepository,
            OrganizationUserRepository organizationUserRepository
    ) {
        this.pricingRepository = pricingRepository;
        this.ownPricingRepository = ownPricingRepository;
        this.requestRepository = requestRepository;
        this.organizationRepository = organizationRepository;
        this.organizationUserRepository = organizationUserRepository;
    }

    @Transactional(readOnly = true)
    public PointPricing pricing() {
        return pricingRepository.findById(PointPricing.ID).orElseThrow();
    }

    public void changePricing(Integer monthlyCents, int discountEvery, int discountPercent) {
        pricing().change(monthlyCents, discountEvery, discountPercent);
    }

    /** O preço que este estabelecimento paga. */
    @Transactional(readOnly = true)
    public PointPricing pricingFor(UUID organizationId) {
        PointPricing standard = pricing();
        return ownPricing(organizationId).map(standard::with).orElse(standard);
    }

    /** A mensalidade de hoje, como texto. Nula quando o preço é a combinar. */
    @Transactional(readOnly = true)
    public String monthly(Organization organization) {
        Long cents = pricingFor(organization.getId()).monthlyFor(organization.getScreenLimit());
        return cents == null ? null : Money.format(cents);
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
    public void changeOwnPricing(UUID organizationId, Integer monthlyCents, Integer discountEvery, Integer discountPercent) {
        lock(organizationId);
        if (monthlyCents == null && discountEvery == null && discountPercent == null) {
            ownPricingRepository.deleteAllByIdInBatch(List.of(organizationId));
            return;
        }
        OrganizationPricing own = ownPricing(organizationId).orElseGet(() -> new OrganizationPricing(organizationId));
        own.change(monthlyCents, discountEvery, discountPercent);
        pricing().with(own); // recusa valores fora do limite
        ownPricingRepository.save(own);
    }

    /**
     * Contrata mais pontos, que valem na hora. Recebe quantos a pessoa via na página:
     * assim um clique repetido não contrata em dobro.
     */
    public PointRequest contract(UUID organizationId, int seenPoints, int quantity) {
        Organization organization = lock(organizationId);
        int current = organization.getScreenLimit();
        if (current != seenPoints) {
            throw new IllegalArgumentException("Seus pontos mudaram para " + current + ". Confira antes de contratar mais.");
        }
        PointRequest request = PointRequest.create(organization, quantity, pricingFor(organizationId).monthlyFor(current + quantity));
        organization.changeScreenLimit(current + quantity);
        return requestRepository.save(request);
    }

    /**
     * Contrata em nome de uma pessoa. Quem tem limite por mês não passa dele: a mensalidade de tudo o que
     * ela já contratou conta, porque continua vindo todo mês.
     */
    public PointRequest contract(UUID organizationId, String buyerEmail, int seenPoints, int quantity) {
        Organization organization = lock(organizationId);
        OrganizationUser buyer = organizationUserRepository.findByUserEmailFetchOrganization(buyerEmail).stream()
                .filter(link -> link.getId().getOrganizationId().equals(organizationId))
                .filter(link -> link.access().can(Permission.POINTS)).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Peça a um administrador para contratar pontos."));
        UUID buyerId = buyer.getId().getUserId();
        PointPricing pricing = pricingFor(organizationId);
        Long added = pricing.getMonthlyCents() == null ? null
                : pricing.monthlyFor(organization.getScreenLimit() + quantity) - pricing.monthlyFor(organization.getScreenLimit());
        Integer limit = buyer.access().monthlyLimitCents();
        if (limit != null && added != null) {
            long used = requestRepository.addedBy(organizationId, buyerId);
            if (used + added > limit) {
                throw new IllegalArgumentException("Seu limite é de " + Money.format(limit) + " por mês. Você já usou "
                        + Money.format(used) + " e isso somaria " + Money.format(added) + ". Peça a um administrador.");
            }
        }
        PointRequest request = contract(organizationId, seenPoints, quantity);
        request.requestedBy(buyerId, added);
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
