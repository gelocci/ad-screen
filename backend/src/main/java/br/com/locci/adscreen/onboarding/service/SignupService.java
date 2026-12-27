package br.com.locci.adscreen.onboarding.service;

import br.com.locci.adscreen.onboarding.dto.CompanyRequest;
import br.com.locci.adscreen.onboarding.dto.RegisterRequest;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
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
    private final OrganizationUserService organizationUserService;
    private final PasswordEncoder passwordEncoder;

    public SignupService(
            OrganizationService organizationService,
            AppUserService appUserService,
            OrganizationUserService organizationUserService,
            PasswordEncoder passwordEncoder
    ) {
        this.organizationService = organizationService;
        this.appUserService = appUserService;
        this.organizationUserService = organizationUserService;
        this.passwordEncoder = passwordEncoder;
    }

    public Organization signUp(RegisterRequest request) {
        AppUser owner = appUserService.create(AppUser.create(
                request.name().strip(),
                request.email().strip().toLowerCase(Locale.ROOT),
                passwordEncoder.encode(request.password())));
        return openCompany(request.organizationName(), request.address(), owner);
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
