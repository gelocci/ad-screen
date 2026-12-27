package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.screen.service.WallService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

@Controller
@RequestMapping({"/admin/screens", "/platform/screens"})
public class AdminScreenController {

    private final ScreenService screenService;
    private final AdminContextService adminContextService;
    private final WallService wallService;

    public AdminScreenController(
            ScreenService screenService,
            AdminContextService adminContextService,
            WallService wallService
    ) {
        this.wallService = wallService;
        this.screenService = screenService;
        this.adminContextService = adminContextService;
    }

    @GetMapping
    public String list(
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model
    ) {
        boolean superAdmin = adminContextService.isSuperAdmin(authentication);
        model.addAttribute("superAdmin", superAdmin);

        if (superAdmin) {
            model.addAttribute("screens", screenService.findAll());
        } else {
            Organization currentOrg = adminContextService.resolveCurrentOrg(
                    authentication, request, response);
            model.addAttribute("currentOrg", currentOrg);
            model.addAttribute("userOrgs", adminContextService.getUserOrganizations(authentication));
            model.addAttribute("walls", wallService.findByOrganization(currentOrg.getId()));
            model.addAttribute("venueManager", adminContextService.isVenueManager(authentication, currentOrg.getId()));
            model.addAttribute("screens",
                    screenService.findByOrganizationId(currentOrg.getId()));
        }

        return "admin/screens/list";
    }

    /** O estabelecimento só desativa a TV. Excluir é de quem administra o AdScreen. */
    @PostMapping("/{screenId}/delete")
    public String delete(@PathVariable UUID screenId, Authentication auth, RedirectAttributes flash) {
        requireSuperAdmin(auth);
        try {
            screenService.delete(screenId);
            flash.addFlashAttribute("success", "TV excluída.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", "Esta TV já não existe.");
        }
        return "redirect:/platform/screens";
    }

    @PostMapping("/delete-abandoned")
    public String deleteAbandoned(Authentication auth, RedirectAttributes flash) {
        requireSuperAdmin(auth);
        int deleted = screenService.deleteAbandoned();
        flash.addFlashAttribute("success", deleted == 0 ? "Nenhuma TV antiga para limpar."
                : deleted == 1 ? "1 TV antiga excluída." : deleted + " TVs antigas excluídas.");
        return "redirect:/platform/screens";
    }

    private void requireSuperAdmin(Authentication auth) {
        if (!adminContextService.isSuperAdmin(auth)) {
            throw new AccessDeniedException("Só quem administra o AdScreen pode excluir TVs.");
        }
    }
}
