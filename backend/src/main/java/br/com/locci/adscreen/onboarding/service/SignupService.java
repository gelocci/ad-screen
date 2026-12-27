package br.com.locci.adscreen.onboarding.service;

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

/** A empresa se cadastra sozinha e já deixa o pedido dos pontos. Ou tudo entra, ou nada. */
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
        Organization organization = organizationService.createNamed(request.organizationName());
        AppUser owner = appUserService.create(AppUser.create(
                request.name().strip(),
                request.email().strip().toLowerCase(Locale.ROOT),
                passwordEncoder.encode(request.password())));
        organizationUserService.linkUserToOrganization(organization.getId(), owner.getId(), OrganizationUserRole.OWNER);
        if (request.points() > 0) {
            pointService.request(organization.getId(), request.points());
        }
    }
}
