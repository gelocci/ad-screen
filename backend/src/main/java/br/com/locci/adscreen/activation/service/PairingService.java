package br.com.locci.adscreen.activation.service;

import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.activation.entity.ActivationSession;
import br.com.locci.adscreen.activation.entity.ActivationSessionStatus;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.service.ScreenRegistration;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.service.OrganizationAccessService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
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
        // só quem cuida das TVs liga uma no local
        List<Organization> orgs = organizationAccessService.findOrganizationsByUserEmail(
                email, Permission.SCREENS);

        if (orgs.isEmpty()) {
            throw new IllegalArgumentException("Entre com a conta de quem cuida das TVs para ativar esta.");
        }

        return orgs;
    }

    @Transactional(readOnly = true)
    public UUID resolveOrganization(UUID requested, List<Organization> orgs) {

        if (orgs.size() == 1) {
            return orgs.get(0).getId();
        }

        if (requested == null) {
            throw new IllegalArgumentException("Escolha a organização.");
        }

        boolean valid = orgs.stream()
                .anyMatch(o -> o.getId().equals(requested));

        if (!valid) {
            throw new IllegalArgumentException("Organização inválida.");
        }

        return requested;
    }

    /** O que a pessoa preenche no celular. replaces: a TV que este aparelho substitui, ou nulo quando ela é nova. */
    public record Answer(UUID organizationId, UUID replaces, String name, String place, String city) {
    }

    /** As TVs que este aparelho pode ser: primeiro as que esperam um, depois as que podem trocar o seu. */
    @Transactional(readOnly = true)
    public List<Screen> replaceable(List<Organization> orgs) {
        return orgs.stream().flatMap(o -> screenService.findByOrganizationIdAndStatus(o.getId(), ScreenStatus.ACTIVE).stream()
                .filter(s -> !s.isAwaitingDevice() || !screenService.isExpired(s.getId()))
                .sorted(Comparator.comparing(Screen::isAwaitingDevice).reversed().thenComparing(Screen::getNumber))).toList();
    }

    /** Cadastradas no painel que ainda não podem receber um aparelho. */
    @Transactional(readOnly = true)
    public List<Screen> drafts(List<Organization> orgs) {
        return orgs.stream().flatMap(o -> screenService.drafts(o.getId()).stream()).toList();
    }

    public ActivationSession confirm(String token, Answer answer, List<Organization> orgs) {
        ActivationSession session = activationSessionService.confirmByToken(token);
        UUID screenId = session.getScreen().getId();
        if (answer.replaces() != null) {
            if (replaceable(orgs).stream().noneMatch(s -> s.getId().equals(answer.replaces()))) {
                throw new IllegalArgumentException("Essa TV não está mais ativa. Leia o QR code de novo.");
            }
            screenService.replaceDevice(answer.replaces(), screenId);
            return activationSessionService.findByToken(token);
        }
        Screen screen = screenService.assignOrganization(screenId, resolveOrganization(answer.organizationId(), orgs));
        boolean named = answer.name() != null && !answer.name().isBlank();
        screenService.register(screenId, new ScreenRegistration(named ? answer.name() : screen.getName(),
                answer.place(), answer.city(), screen.getOpensAt(), screen.getClosesAt(), screen.getMount(), screen.getAddress()));
        return session;
    }
}
