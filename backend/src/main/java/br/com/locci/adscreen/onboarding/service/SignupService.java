package br.com.locci.adscreen.onboarding.service;

import br.com.locci.adscreen.onboarding.dto.CompanyRequest;
import br.com.locci.adscreen.onboarding.dto.RegisterRequest;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.points.service.PointService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** A empresa se cadastra sozinha e já sai com os pontos que escolheu. Ou tudo entra, ou nada. */
@Service
@Transactional
public class SignupService {

    private final OrganizationService organizationService;
    private final AppUserService appUserService;
    private final OrganizationUserService organizationUserService;
    private final PointService pointService;
    private final PasswordEncoder passwordEncoder;

    public SignupService(
            OrganizationService organizationService,
            AppUserService appUserService,
            OrganizationUserService organizationUserService,
            PointService pointService,
            PasswordEncoder passwordEncoder
    ) {
        this.organizationService = organizationService;
        this.appUserService = appUserService;
        this.organizationUserService = organizationUserService;
        this.pointService = pointService;
        this.passwordEncoder = passwordEncoder;
    }

    public void signUp(RegisterRequest request) {
        AppUser owner = appUserService.create(AppUser.create(
                request.name().strip(),
                request.email().strip().toLowerCase(Locale.ROOT),
                passwordEncoder.encode(request.password())));
        openCompany(request.organizationName(), request.points(), owner);
    }

    /** A empresa de quem já entrou com a conta gelocci. */
    public void signUp(CompanyRequest request, String ownerEmail) {
        openCompany(request.organizationName(), request.points(), appUserService.findByEmail(ownerEmail));
    }

    private void openCompany(String name, int points, AppUser owner) {
        Organization organization = organizationService.createNamed(name);
        organizationUserService.linkUserToOrganization(organization.getId(), owner.getId(), OrganizationUserRole.OWNER);
        if (points > 0) {
            pointService.contract(organization.getId(), organization.getScreenLimit(), points);
        }
    }
}
