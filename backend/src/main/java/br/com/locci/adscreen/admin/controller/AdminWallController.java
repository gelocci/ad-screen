package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.Wall;
import br.com.locci.adscreen.screen.entity.WallShape;
import br.com.locci.adscreen.screen.service.WallService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

/** Painéis de várias TVs. Só quem responde pelo local mexe neles. */
@Controller
@RequestMapping("/admin/walls")
public class AdminWallController {

    private final WallService wallService;
    private final OrganizationService organizationService;
    private final AdminContextService context;

    public AdminWallController(WallService wallService, OrganizationService organizationService,
                               AdminContextService context) {
        this.organizationService = organizationService;
        this.wallService = wallService;
        this.context = context;
    }

    @GetMapping("/new")
    public String newForm(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org == null) {
            return "redirect:/platform/screens"; // a plataforma vê todas as TVs, mas não monta painel
        }
        context.requireAny(auth, org.getId(), Permission.SCREENS);
        model.addAttribute("organization", org);
        model.addAttribute("shapes", WallShape.values());
        model.addAttribute("screens", wallService.availableFor(org.getId()));
        return "admin/walls/form";
    }

    @PostMapping
    public String create(@RequestParam UUID organizationId, @RequestParam String name, @RequestParam WallShape shape,
                         @RequestParam(required = false) List<UUID> screens,
                         @RequestParam(required = false) String infoText,
                         @RequestParam(required = false) String infoLink,
                         Authentication auth, RedirectAttributes flash) {
        context.requireAny(auth, organizationId, Permission.SCREENS);
        try {
            Wall wall = wallService.create(organizationService.findById(organizationId), name, shape, screens,
                    infoText, infoLink);
            return "redirect:/admin/walls/" + wall.getId();
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/walls/new";
        }
    }

    @GetMapping("/{id}")
    public String show(@PathVariable UUID id, Authentication auth, HttpServletRequest request,
                       HttpServletResponse response, Model model) {
        Wall wall = wallService.find(id);
        context.requireAny(auth, wall.getOrganization().getId(), Permission.SCREENS);
        context.fillContext(auth, request, response, model);
        model.addAttribute("wall", wall);
        model.addAttribute("screens", wallService.screensOf(id));
        return "admin/walls/show";
    }

    @PostMapping("/{id}")
    public String configure(@PathVariable UUID id, @RequestParam String name, @RequestParam(defaultValue = "2") int gap,
                            @RequestParam(defaultValue = "false") boolean turnedLeft,
                            @RequestParam(required = false) String infoText,
                            @RequestParam(required = false) String infoLink,
                            Authentication auth, RedirectAttributes flash) {
        requireManager(auth, id);
        return change(id, flash, "Painel salvo.",
                () -> wallService.configure(id, name, gap, turnedLeft, infoText, infoLink));
    }

    @PostMapping("/{id}/assemble")
    public String assemble(@PathVariable UUID id, @RequestParam(required = false) List<Integer> numbers,
                           Authentication auth, RedirectAttributes flash) {
        requireManager(auth, id);
        return change(id, flash, "Painel montado. As TVs começam a passar juntas em alguns segundos.",
                () -> wallService.assemble(id, numbers));
    }

    @PostMapping("/{id}/reassemble")
    public String reassemble(@PathVariable UUID id, Authentication auth, RedirectAttributes flash) {
        requireManager(auth, id);
        return change(id, flash, "As TVs vão mostrar os números de novo.", () -> wallService.reassemble(id));
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable UUID id, Authentication auth, RedirectAttributes flash) {
        requireManager(auth, id);
        wallService.dissolve(id);
        flash.addFlashAttribute("success", "Painel desfeito. Cada TV voltou à própria programação.");
        return "redirect:/admin/ads";
    }

    private void requireManager(Authentication auth, UUID wallId) {
        context.requireAny(auth, wallService.find(wallId).getOrganization().getId(), Permission.SCREENS);
    }

    private static String change(UUID id, RedirectAttributes flash, String done, Runnable action) {
        try {
            action.run();
            flash.addFlashAttribute("success", done);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/walls/" + id;
    }
}
