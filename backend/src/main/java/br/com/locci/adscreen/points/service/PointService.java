package br.com.locci.adscreen.points.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.entity.PointRequest.Status;
import br.com.locci.adscreen.points.repository.PointPricingRepository;
import br.com.locci.adscreen.points.repository.PointRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

/** Pontos: o estabelecimento pede, o AdScreen libera. Todas as mudanças seguram a linha da organização. */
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

    /** Um pedido por vez: pedir de novo troca o que ainda está aguardando. */
    public PointRequest request(UUID organizationId, int quantity) {
        Organization organization = lock(organizationId);
        requestRepository.findByOrganization_IdAndStatus(organizationId, Status.PENDING).ifPresent(old -> {
            requestRepository.delete(old);
            requestRepository.flush();
        });
        return requestRepository.save(PointRequest.create(organization, quantity,
                pricing().monthlyFor(organization.getScreenLimit() + quantity)));
    }

    public void cancel(UUID organizationId) {
        lock(organizationId);
        requestRepository.findByOrganization_IdAndStatus(organizationId, Status.PENDING)
                .ifPresent(requestRepository::delete);
    }

    /** Recebe a quantidade vista na página: se o pedido mudou, nada é liberado. */
    public PointRequest approve(UUID requestId, int seenQuantity) {
        PointRequest request = pending(requestId);
        if (request.getQuantity() != seenQuantity) {
            throw new IllegalArgumentException("O pedido mudou. Confira de novo.");
        }
        request.decide(Status.APPROVED);
        Organization organization = request.getOrganization();
        organization.changeScreenLimit(organization.getScreenLimit() + request.getQuantity());
        return request;
    }

    public PointRequest decline(UUID requestId) {
        PointRequest request = pending(requestId);
        request.decide(Status.DECLINED);
        return request;
    }

    private PointRequest pending(UUID requestId) {
        UUID organizationId = requestRepository.findOrganizationId(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Este pedido foi trocado ou cancelado."));
        // primeiro a trava, depois a leitura: assim dois cliques não liberam em dobro
        lock(organizationId);
        return requestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Este pedido foi trocado ou cancelado."));
    }

    private Organization lock(UUID organizationId) {
        return organizationRepository.findForUpdate(organizationId)
                .orElseThrow(() -> new NoSuchElementException("Estabelecimento não encontrado."));
    }

    @Transactional(readOnly = true)
    public List<PointRequest> pendingRequests() {
        return requestRepository.findByStatusOrderByCreatedAt(Status.PENDING);
    }

    @Transactional(readOnly = true)
    public long countPending() {
        return requestRepository.countByStatus(Status.PENDING);
    }

    @Transactional(readOnly = true)
    public Optional<PointRequest> latestFor(UUID organizationId) {
        return requestRepository.findFirstByOrganization_IdOrderByCreatedAtDesc(organizationId);
    }
}
