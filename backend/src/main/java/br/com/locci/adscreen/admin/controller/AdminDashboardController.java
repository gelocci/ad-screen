package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.admin.service.DashboardService;
import br.com.locci.adscreen.contact.repository.ContactMessageRepository;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping({"/admin", "/platform"})
public class AdminDashboardController {

    private final OrganizationRepository organizationRepository;
    private final AppUserRepository appUserRepository;
    private final ScreenRepository screenRepository;
    private final AdminContextService adminContextService;
    private final ContactMessageRepository contactMessageRepository;
    private final DashboardService dashboardService;
    private final OrganizationAddress address;

    public AdminDashboardController(
            OrganizationRepository organizationRepository,
            AppUserRepository appUserRepository,
            ScreenRepository screenRepository,
            AdminContextService adminContextService,
            ContactMessageRepository contactMessageRepository,
            DashboardService dashboardService,
            OrganizationAddress address
    ) {
        this.address = address;
        this.organizationRepository = organizationRepository;
        this.appUserRepository = appUserRepository;
        this.screenRepository = screenRepository;
        this.adminContextService = adminContextService;
        this.contactMessageRepository = contactMessageRepository;
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public String dashboard(
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model
    ) {
        boolean superAdmin = adminContextService.isSuperAdmin(authentication);
        model.addAttribute("superAdmin", superAdmin);

        if (superAdmin) {
            model.addAttribute("totalOrganizations", organizationRepository.countBy());
            model.addAttribute("totalUsers", appUserRepository.countBy());
            model.addAttribute("activeScreens", screenRepository.countByStatus(ScreenStatus.ACTIVE));
            model.addAttribute("pendingScreens", screenRepository.countByStatus(ScreenStatus.PENDING));
            model.addAttribute("waitingMessages", contactMessageRepository.countByAnsweredFalse());
        } else {
            Organization currentOrg = adminContextService.fillContext(authentication, request, response, model);
            model.addAttribute("canEdit", adminContextService.canEdit(authentication, currentOrg.getId()));
            model.addAttribute("canActivate", adminContextService.can(authentication, currentOrg.getId(), Permission.SCREENS));
            model.addAttribute("canContract", adminContextService.can(authentication, currentOrg.getId(), Permission.POINTS));
            model.addAttribute("activateUrl",
                    address.main() + "/activate");
            model.addAttribute("dashboard", dashboardService.of(currentOrg));
            return "admin/home";
        }

        return "admin/dashboard";
    }
}
