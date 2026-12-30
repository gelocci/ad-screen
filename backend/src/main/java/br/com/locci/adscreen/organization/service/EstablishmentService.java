package br.com.locci.adscreen.organization.service;

import br.com.locci.adscreen.audit.AuditKind;
import br.com.locci.adscreen.audit.AuditTrail;
import br.com.locci.adscreen.points.service.PointService;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.ad.repository.AdRepository;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.screen.repository.ScreenTermRepository;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import br.com.locci.adscreen.user.repository.OrganizationUserRepository;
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

    /** O que some junto com o estabelecimento. */
    public record Belongings(long screens, long ads, int accounts) {
    }

    private final OrganizationService organizationService;
    private final OrganizationRepository organizationRepository;
    private final OrganizationUserService organizationUserService;
    private final AppUserRepository appUserRepository;
    private final ScreenRepository screenRepository;
    private final InviteService inviteService;
    private final OrganizationUserRepository organizationUserRepository;
    private final AdRepository adRepository;
    private final ScreenTermRepository termRepository;
    private final AuditTrail audit;

    public EstablishmentService(
            OrganizationService organizationService,
            OrganizationRepository organizationRepository,
            OrganizationUserService organizationUserService,
            AppUserRepository appUserRepository,
            ScreenRepository screenRepository,
            InviteService inviteService,
            OrganizationUserRepository organizationUserRepository,
            AdRepository adRepository,
            ScreenTermRepository termRepository,
            AuditTrail audit
    ) {
        this.audit = audit;
        this.organizationService = organizationService;
        this.organizationRepository = organizationRepository;
        this.organizationUserService = organizationUserService;
        this.appUserRepository = appUserRepository;
        this.screenRepository = screenRepository;
        this.inviteService = inviteService;
        this.organizationUserRepository = organizationUserRepository;
        this.adRepository = adRepository;
        this.termRepository = termRepository;
    }

    public Registration register(String name, int screenLimit, String ownerName, String ownerEmail) {
        String email = ownerEmail == null ? "" : ownerEmail.strip().toLowerCase(Locale.ROOT);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("Confira o e-mail do administrador.");
        }
        if (ownerName == null || ownerName.isBlank()) {
            throw new IllegalArgumentException("Escreva o nome do administrador.");
        }

        Organization organization = organizationService.createNamed(name);
        organization.changeScreenLimit(screenLimit);
        organizationRepository.save(organization);
        termRepository.grant(organization.getId(), screenLimit, PointService.STANDARD_MONTHS);

        AppUser owner = appUserRepository.findByEmail(email).orElseGet(() ->
                appUserRepository.save(AppUser.create(ownerName.strip(), email, AppUser.LOCKED_PASSWORD)));
        if (owner.isSuperAdmin()) {
            throw new IllegalArgumentException("Este e-mail é de quem administra o AdScreen. Use o do administrador da organização.");
        }
        organizationUserService.linkUserToOrganization(organization.getId(), owner.getId(), OrganizationUserRole.OWNER);

        return new Registration(organization,
                owner.hasAccess() ? Optional.empty() : Optional.of(inviteService.createFor(owner.getId())));
    }

    @Transactional(readOnly = true)
    public Belongings belongingsOf(UUID id) {
        return new Belongings(screenRepository.countByOrganization_Id(id), adRepository.countByOrganization_Id(id),
                organizationUserRepository.findUsersOnlyIn(id).size());
    }

    /** Não tem volta, por isso pede o nome escrito. */
    public void delete(UUID id, String typedName) {
        Organization organization = organizationRepository.findForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Organização não encontrada."));
        if (typedName == null || !typedName.strip().equalsIgnoreCase(organization.getName().strip())) {
            throw new IllegalArgumentException("O nome não confere. Nada foi excluído.");
        }
        var accounts = organizationUserRepository.findUsersOnlyIn(id);
        Belongings lost = belongingsOf(id);
        audit.record(AuditKind.OTHER, id, "Excluiu a organização " + organization.getName(),
                "TVs: " + lost.screens() + "\nAnúncios: " + lost.ads() + "\nContas: " + accounts.size(), null);
        screenRepository.deleteAllOf(id);
        organizationRepository.deleteWithEverything(id);
        appUserRepository.deleteAllByIdInBatch(accounts);
    }

    /** Libera ou tira os serviços à parte. */
    public void changeServices(UUID id, boolean roadTraffic, boolean premiumAds, boolean googleReviews) {
        Organization organization = organizationRepository.findForUpdate(id).orElseThrow(() -> new IllegalArgumentException("Organização não encontrada."));
        organization.allowRoadTraffic(roadTraffic);
        organization.allowPremiumAds(premiumAds);
        organization.allowGoogleReviews(googleReviews);
    }

    public void update(UUID id, String name, int screenLimit) {
        Organization organization = organizationRepository.findForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Organização não encontrada."));
        long active = screenRepository.countByOrganization_IdAndStatus(id, ScreenStatus.ACTIVE);
        if (screenLimit < active) {
            throw new IllegalArgumentException("TVs ativadas hoje: " + active
                    + ". Desative as que sobram antes de diminuir a quantidade.");
        }
        organization.rename(name);
        termRepository.grant(id, Math.max(0, screenLimit - organization.getScreenLimit()), PointService.STANDARD_MONTHS);
        organization.changeScreenLimit(screenLimit);
        // o tempo pago que ficou sem TV sai junto, a começar pelo que vence antes
        var free = termRepository.findFree(id);
        long extra = termRepository.countByOrganizationId(id) - screenLimit;
        if (extra > 0) {
            termRepository.deleteAll(free.subList((int) Math.max(0, free.size() - extra), free.size()));
        }
    }
}
