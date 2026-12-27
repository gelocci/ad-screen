package br.com.locci.adscreen.organization.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import br.com.locci.adscreen.user.service.InviteService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** O que o dono do AdScreen faz com os estabelecimentos: cadastra, define o dono e habilita TVs. */
@Service
@Transactional
public class EstablishmentService {

    /** O convite vem vazio quando a pessoa já tinha acesso por outro estabelecimento. */
    public record Registration(Organization organization, Optional<String> inviteToken) {
    }

    private final OrganizationService organizationService;
    private final OrganizationRepository organizationRepository;
    private final OrganizationUserService organizationUserService;
    private final AppUserRepository appUserRepository;
    private final ScreenRepository screenRepository;
    private final InviteService inviteService;

    public EstablishmentService(
            OrganizationService organizationService,
            OrganizationRepository organizationRepository,
            OrganizationUserService organizationUserService,
            AppUserRepository appUserRepository,
            ScreenRepository screenRepository,
            InviteService inviteService
    ) {
        this.organizationService = organizationService;
        this.organizationRepository = organizationRepository;
        this.organizationUserService = organizationUserService;
        this.appUserRepository = appUserRepository;
        this.screenRepository = screenRepository;
        this.inviteService = inviteService;
    }

    public Registration register(String name, int screenLimit, String ownerName, String ownerEmail) {
        String email = ownerEmail == null ? "" : ownerEmail.strip().toLowerCase(Locale.ROOT);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("Confira o e-mail do dono.");
        }
        if (ownerName == null || ownerName.isBlank()) {
            throw new IllegalArgumentException("Escreva o nome do dono.");
        }

        Organization organization = organizationService.createNamed(name);
        organization.changeScreenLimit(screenLimit);
        organizationRepository.save(organization);

        AppUser owner = appUserRepository.findByEmail(email).orElseGet(() ->
                appUserRepository.save(AppUser.create(ownerName.strip(), email, AppUser.LOCKED_PASSWORD)));
        if (owner.isSuperAdmin()) {
            throw new IllegalArgumentException("Este e-mail é de um administrador do AdScreen. Use o e-mail do dono.");
        }
        organizationUserService.linkUserToOrganization(organization.getId(), owner.getId(), OrganizationUserRole.OWNER);

        return new Registration(organization,
                owner.hasAccess() ? Optional.empty() : Optional.of(inviteService.createFor(owner.getId())));
    }

    public void update(UUID id, String name, int screenLimit) {
        Organization organization = organizationRepository.findForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Estabelecimento não encontrado."));
        long active = screenRepository.countByOrganization_Id(id);
        if (screenLimit < active) {
            throw new IllegalArgumentException("TVs ativadas hoje: " + active
                    + ". Desative as que sobram antes de diminuir a quantidade.");
        }
        organization.rename(name);
        organization.changeScreenLimit(screenLimit);
    }
}
