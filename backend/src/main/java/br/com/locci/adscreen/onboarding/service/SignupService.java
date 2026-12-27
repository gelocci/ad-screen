package br.com.locci.adscreen.onboarding.service;

import br.com.locci.adscreen.onboarding.dto.CompanyRequest;
import br.com.locci.adscreen.onboarding.dto.RegisterRequest;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** A empresa se cadastra sozinha de graça; os pontos ela contrata depois. Ou tudo entra, ou nada. */
@Service
@Transactional
public class SignupService {

    private final OrganizationService organizationService;
    private final AppUserService appUserService;
    private final AppUserRepository appUserRepository;
    private final OrganizationUserService organizationUserService;
    private final PasswordEncoder passwordEncoder;

    public SignupService(
            OrganizationService organizationService,
            AppUserService appUserService,
            AppUserRepository appUserRepository,
            OrganizationUserService organizationUserService,
            PasswordEncoder passwordEncoder
    ) {
        this.organizationService = organizationService;
        this.appUserService = appUserService;
        this.appUserRepository = appUserRepository;
        this.organizationUserService = organizationUserService;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * O mesmo e-mail pode ter várias organizações. Se ele já tem conta, a senha precisa ser a dela, para ninguém
     * usar o e-mail dos outros, e a conta fica como está.
     */
    public Organization signUp(RegisterRequest request) {
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        AppUser owner = appUserRepository.findByEmail(email).map(account -> confirm(account, request.password()))
                .orElseGet(() -> appUserService.create(AppUser.create(
                        request.name().strip(), email, passwordEncoder.encode(request.password()))));
        return openCompany(request.organizationName(), request.address(), owner);
    }

    private AppUser confirm(AppUser account, String password) {
        if (!account.getActive() || !passwordEncoder.matches(password, account.getPasswordHash())) {
            throw new AccountExistsException();
        }
        if (account.isSuperAdmin()) {
            throw new IllegalArgumentException("Esta conta administra o AdScreen. Use outro e-mail para a organização.");
        }
        return account;
    }

    /** A empresa de quem já entrou com a conta gelocci. */
    public Organization signUp(CompanyRequest request, String ownerEmail) {
        return openCompany(request.organizationName(), request.address(), appUserService.findByEmail(ownerEmail));
    }

    private Organization openCompany(String name, String address, AppUser owner) {
        Organization organization = address == null || address.isBlank()
                ? organizationService.createNamed(name) : organizationService.createNamed(name, address);
        organizationUserService.linkUserToOrganization(organization.getId(), owner.getId(), OrganizationUserRole.OWNER);
        return organization;
    }
}
