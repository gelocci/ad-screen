package br.com.locci.adscreen.activation.service;

import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.activation.entity.ActivationSession;
import br.com.locci.adscreen.activation.entity.ActivationSessionStatus;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.service.OrganizationAccessService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class PairingService {

    private final ActivationSessionService activationSessionService;
    private final ScreenService screenService;
    private final OrganizationAccessService organizationAccessService;

    public PairingService(
            ActivationSessionService activationSessionService,
            ScreenService screenService,
            OrganizationAccessService organizationAccessService
    ) {
        this.activationSessionService = activationSessionService;
        this.screenService = screenService;
        this.organizationAccessService = organizationAccessService;
    }

    @Transactional(readOnly = true)
    public ActivationSession getSession(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token de ativação não informado.");
        }
        return activationSessionService.findByToken(token);
    }

    public ActivationSession expireIfNeeded(ActivationSession session) {
        if (session.getStatus() == ActivationSessionStatus.PENDING &&
            activationSessionService.isExpired(session)) {
            return activationSessionService.expire(session.getId());
        }
        return session;
    }

    @Transactional(readOnly = true)
    public List<Organization> getUserOrganizations(String email) {
        // só quem responde pelo local liga TVs nele
        List<Organization> orgs = organizationAccessService.findOrganizationsByUserEmail(
                email, OrganizationUserRole.OWNER, OrganizationUserRole.ADMIN);

        if (orgs.isEmpty()) {
            throw new IllegalArgumentException("Entre com a conta do dono do estabelecimento para ativar a TV.");
        }

        return orgs;
    }

    @Transactional(readOnly = true)
    public UUID resolveOrganization(UUID requested, List<Organization> orgs) {

        if (orgs.size() == 1) {
            return orgs.get(0).getId();
        }

        if (requested == null) {
            throw new IllegalArgumentException("Escolha o estabelecimento.");
        }

        boolean valid = orgs.stream()
                .anyMatch(o -> o.getId().equals(requested));

        if (!valid) {
            throw new IllegalArgumentException("Estabelecimento inválido.");
        }

        return requested;
    }

    public ActivationSession confirm(String token, UUID organizationId, String screenName) {
        ActivationSession session = activationSessionService.confirmByToken(token);
        UUID screenId = session.getScreen().getId();
        screenService.assignOrganization(screenId, organizationId);
        if (screenName != null && !screenName.isBlank()) {
            screenService.configure(screenId, screenName, false);
        }
        return session;
    }
}
