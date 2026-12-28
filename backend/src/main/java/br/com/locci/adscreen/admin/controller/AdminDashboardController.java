package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.admin.service.DashboardService;
import br.com.locci.adscreen.admin.service.PlatformService;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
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

    private final AdminContextService adminContextService;
    private final DashboardService dashboardService;
    private final PlatformService platformService;
    private final OrganizationAddress address;

    public AdminDashboardController(AdminContextService adminContextService, DashboardService dashboardService,
                                    PlatformService platformService, OrganizationAddress address) {
        this.adminContextService = adminContextService;
        this.dashboardService = dashboardService;
        this.platformService = platformService;
        this.address = address;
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
            model.addAttribute("overview", platformService.overview());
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
