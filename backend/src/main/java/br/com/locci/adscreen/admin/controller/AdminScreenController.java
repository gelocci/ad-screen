package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.admin.service.DashboardService;
import br.com.locci.adscreen.admin.service.DashboardService.Entry;
import br.com.locci.adscreen.admin.service.DashboardService.ScreenList;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.service.ScreenRegistration;
import br.com.locci.adscreen.screen.service.ScreenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** O cadastro das TVs. O que passa nelas fica em AdminPlaylistController. */
@Controller
@RequestMapping({"/admin/screens", "/platform/screens"})
public class AdminScreenController {

    private final ScreenService screenService;
    private final AdminContextService context;
    private final DashboardService dashboardService;
    private final OrganizationAddress address;

    public AdminScreenController(ScreenService screenService, AdminContextService context,
                                 DashboardService dashboardService, OrganizationAddress address) {
        this.address = address;
        this.dashboardService = dashboardService;
        this.screenService = screenService;
        this.context = context;
    }

    @GetMapping
    public String list(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org == null) {
            model.addAttribute("screens", screenService.findAll());
            model.addAttribute("zone", ZoneId.of("America/Sao_Paulo"));
            return "admin/screens/platform";
        }
        fillPermissions(model, auth, org.getId());
        model.addAttribute("list", dashboardService.screensOf(org));
        model.addAttribute("activateUrl", activateUrl());
        return "admin/screens/list";
    }

    /** Como ativar. O cadastro em si é feito no celular, depois de ler o QR code. */
    @GetMapping("/new")
    public String activate(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org == null) {
            return "redirect:/platform/screens";
        }
        context.requireAny(auth, org.getId(), Permission.SCREENS);
        model.addAttribute("list", dashboardService.screensOf(org));
        model.addAttribute("activateUrl", activateUrl());
        return "admin/screens/activate";
    }

    @GetMapping("/{screenId}")
    public String edit(@PathVariable UUID screenId, Authentication auth, HttpServletRequest request,
                       HttpServletResponse response, Model model) {
        Screen screen = owned(screenId);
        UUID organizationId = screen.getOrganization().getId();
        context.requireMember(auth, organizationId);
        context.fillContext(auth, request, response, model);
        fillPermissions(model, auth, organizationId);
        model.addAttribute("entry", dashboardService.entry(screen));
        model.addAttribute("activateUrl", activateUrl());
        return "admin/screens/edit";
    }

    @PostMapping("/{screenId}")
    public String save(@PathVariable UUID screenId, @RequestParam String name,
                       @RequestParam(required = false) String place, @RequestParam(required = false) String city,
                       @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime opensAt,
                       @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime closesAt,
                       Authentication auth, RedirectAttributes flash) {
        context.requireAny(auth, owned(screenId).getOrganization().getId(), Permission.SCREENS);
        try {
            screenService.register(screenId, new ScreenRegistration(name, place, city, opensAt, closesAt));
            flash.addFlashAttribute("success", "TV salva.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/screens/" + screenId;
    }

    /** Cada TV ligada do estabelecimento mostra o número dela. */
    @PostMapping("/identify")
    public String identifyAll(Authentication auth, HttpServletRequest request, HttpServletResponse response,
                              RedirectAttributes flash) {
        if (context.isSuperAdmin(auth)) {
            throw new AccessDeniedException("Só quem trabalha no local vê as TVs dele.");
        }
        Organization org = context.resolveCurrentOrg(auth, request, response);
        context.requireAny(auth, org.getId(), Permission.ADS, Permission.SCREENS);
        ScreenList list = dashboardService.screensOf(org);
        screenService.identify(list.entries().stream().map(Entry::screen).toList());
        flash.addFlashAttribute("identifying", true);
        return "redirect:/admin/screens";
    }

    @PostMapping("/{screenId}/identify")
    public String identify(@PathVariable UUID screenId, Authentication auth, RedirectAttributes flash) {
        Screen screen = owned(screenId);
        if (!context.isSuperAdmin(auth)) {
            context.requireAny(auth, screen.getOrganization().getId(), Permission.ADS, Permission.SCREENS);
        }
        screenService.identify(List.of(screen));
        flash.addFlashAttribute("identifying", true);
        return "redirect:/admin/screens/" + screenId;
    }

    /** O dono do local ou o AdScreen. A TV volta ao QR code, e o ponto fica livre. */
    @PostMapping("/{screenId}/release")
    public String release(@PathVariable UUID screenId, Authentication auth, RedirectAttributes flash) {
        UUID organizationId = owned(screenId).getOrganization().getId();
        boolean superAdmin = context.isSuperAdmin(auth);
        if (!superAdmin) {
            context.requireAny(auth, organizationId, Permission.SCREENS);
        }
        screenService.release(screenId);
        flash.addFlashAttribute("success", "TV desativada. Ela voltou a mostrar o QR code e a vaga está livre.");
        return superAdmin ? "redirect:/platform/organizations/" + organizationId : "redirect:/admin/screens";
    }

    /** O dono do local exclui as dele. O AdScreen, qualquer uma, até as que nunca foram ativadas. */
    @PostMapping("/{screenId}/delete")
    public String delete(@PathVariable UUID screenId, Authentication auth, RedirectAttributes flash) {
        boolean superAdmin = context.isSuperAdmin(auth);
        if (!superAdmin) {
            context.requireAny(auth, owned(screenId).getOrganization().getId(), Permission.SCREENS);
        }
        try {
            String name = screenService.findById(screenId).getName();
            screenService.delete(screenId);
            flash.addFlashAttribute("success", name + " foi excluída." + (superAdmin ? "" : " O ponto dela está livre."));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", "Esta TV já não existe.");
        }
        return superAdmin ? "redirect:/platform/screens" : "redirect:/admin/screens";
    }

    @PostMapping("/delete-abandoned")
    public String deleteAbandoned(Authentication auth, RedirectAttributes flash) {
        if (!context.isSuperAdmin(auth)) {
            throw new AccessDeniedException("Só quem administra o AdScreen pode limpar as TVs.");
        }
        int deleted = screenService.deleteAbandoned();
        flash.addFlashAttribute("success", deleted == 0 ? "Nenhuma TV antiga para limpar."
                : deleted == 1 ? "1 TV antiga excluída." : deleted + " TVs antigas excluídas.");
        return "redirect:/platform/screens";
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public void unknownScreen(HttpServletResponse response) throws IOException {
        response.sendError(HttpStatus.NOT_FOUND.value());
    }

    private Screen owned(UUID screenId) {
        Screen screen = screenService.findById(screenId);
        if (screen.getOrganization() == null) {
            throw new AccessDeniedException("Esta TV ainda não foi ativada.");
        }
        return screen;
    }

    private void fillPermissions(Model model, Authentication auth, UUID organizationId) {
        model.addAttribute("canEdit", context.canEdit(auth, organizationId));
        model.addAttribute("canContract", context.can(auth, organizationId, Permission.POINTS));
        model.addAttribute("venueManager", context.can(auth, organizationId, Permission.SCREENS));
    }

    private String activateUrl() {
        return address.main() + "/activate";
    }
}
