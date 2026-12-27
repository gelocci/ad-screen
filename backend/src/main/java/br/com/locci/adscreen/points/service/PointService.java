package br.com.locci.adscreen.points.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.repository.PointPricingRepository;
import br.com.locci.adscreen.points.repository.PointRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

/** Pontos: o estabelecimento contrata sozinho. As mudanças seguram a linha da organização. */
@Service
@Transactional
public class PointService {

    private final PointPricingRepository pricingRepository;
    private final PointRequestRepository requestRepository;
    private final OrganizationRepository organizationRepository;

    public PointService(
            PointPricingRepository pricingRepository,
            PointRequestRepository requestRepository,
            OrganizationRepository organizationRepository
    ) {
        this.pricingRepository = pricingRepository;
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
        PointRequest request = PointRequest.create(organization, quantity, pricing().monthlyFor(current + quantity));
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
