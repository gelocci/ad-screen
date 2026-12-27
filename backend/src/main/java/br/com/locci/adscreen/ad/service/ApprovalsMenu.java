package br.com.locci.adscreen.ad.service;

import br.com.locci.adscreen.ad.entity.PlacementStatus;
import br.com.locci.adscreen.ad.repository.AdPlacementRepository;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** "Aprovações" só entra no menu de quem abriu uma TV para anunciantes de fora ou tem pedido esperando. */
@Component("approvalsMenu")
public class ApprovalsMenu {

    private final AdminContextService context;
    private final ScreenRepository screenRepository;
    private final AdPlacementRepository placementRepository;

    public ApprovalsMenu(AdminContextService context, ScreenRepository screenRepository,
                         AdPlacementRepository placementRepository) {
        this.context = context;
        this.screenRepository = screenRepository;
        this.placementRepository = placementRepository;
    }

    public boolean isVisible() {
        Authentication person = SecurityContextHolder.getContext().getAuthentication();
        return context.getUserOrganizations(person).stream().anyMatch(org -> isUsedBy(person, org.getId()));
    }

    private boolean isUsedBy(Authentication person, UUID organizationId) {
        return context.isVenueManager(person, organizationId)
                && (screenRepository.existsByOrganization_IdAndAcceptsThirdPartyTrue(organizationId)
                || placementRepository.existsByScreen_Organization_IdAndStatus(organizationId, PlacementStatus.PENDING));
    }
}
