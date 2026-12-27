package br.com.locci.adscreen.points.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.points.entity.OrganizationPricing;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.repository.OrganizationPricingRepository;
import br.com.locci.adscreen.points.repository.PointPricingRepository;
import br.com.locci.adscreen.points.repository.PointRequestRepository;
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

    public PointService(
            PointPricingRepository pricingRepository,
            OrganizationPricingRepository ownPricingRepository,
            PointRequestRepository requestRepository,
            OrganizationRepository organizationRepository
    ) {
        this.pricingRepository = pricingRepository;
        this.ownPricingRepository = ownPricingRepository;
        this.requestRepository = requestRepository;
        this.organizationRepository = organizationRepository;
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

    private Organization lock(UUID organizationId) {
        return organizationRepository.findForUpdate(organizationId)
                .orElseThrow(() -> new NoSuchElementException("Estabelecimento não encontrado."));
    }

    @Transactional(readOnly = true)
    public List<PointRequest> latest() {
        return requestRepository.findTop20ByOrderByCreatedAtDesc();
    }
}
