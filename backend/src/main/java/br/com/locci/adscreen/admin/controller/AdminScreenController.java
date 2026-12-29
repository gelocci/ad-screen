package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.admin.service.DashboardService;
import br.com.locci.adscreen.admin.service.DashboardService.Entry;
import br.com.locci.adscreen.admin.service.DashboardService.ScreenList;
import br.com.locci.adscreen.admin.service.PlatformService;
import br.com.locci.adscreen.admin.service.PlatformService.Kind;
import br.com.locci.adscreen.admin.service.PlatformService.Unclaimed;
import br.com.locci.adscreen.admin.service.PlatformService.Venue;
import br.com.locci.adscreen.monitor.AlertService;
import br.com.locci.adscreen.monitor.ScreenTest;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenMount;
import br.com.locci.adscreen.screen.service.ScreenRegistration;
import br.com.locci.adscreen.screen.service.ScreenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** O cadastro das TVs. O que passa nelas fica em AdminPlaylistController. */
@Controller
@RequestMapping({"/admin/screens", "/platform/screens"})
public class AdminScreenController {

    private final ScreenService screenService;
    private final AdminContextService context;
    private final DashboardService dashboardService;
    private final OrganizationAddress address;
    private final PlatformService platformService;
    private final ScreenTest screenTest;
    private final AlertService alertService;

    public AdminScreenController(ScreenService screenService, AdminContextService context,
                                 DashboardService dashboardService, OrganizationAddress address,
                                 PlatformService platformService, ScreenTest screenTest, AlertService alertService) {
        this.alertService = alertService;
        this.screenTest = screenTest;
        this.platformService = platformService;
        this.address = address;
        this.dashboardService = dashboardService;
        this.screenService = screenService;
        this.context = context;
    }

    @GetMapping
    public String list(@RequestParam(required = false) UUID organizationId, @RequestParam(required = false) Kind show,
                       Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org == null) {
            fillPlatform(model, organizationId, show);
            return "admin/screens/platform";
        }
        fillPermissions(model, auth, org.getId());
        model.addAttribute("list", dashboardService.screensOf(org));
        model.addAttribute("activateUrl", activateUrl());
        model.addAttribute("alerts", alertService.settings(org).orElse(null));
        return "admin/screens/list";
    }

    /** As TVs de todas as organizações, ou só as de uma. As não ativadas ainda não são de ninguém. */
    private void fillPlatform(Model model, UUID organizationId, Kind show) {
        List<Venue> all = platformService.venues();
        List<Venue> chosen = all.stream()
                .filter(v -> organizationId == null || v.organization().getId().equals(organizationId)).toList();
        List<Unclaimed> unclaimed = organizationId == null ? platformService.unclaimed() : List.of();
        Map<Kind, Long> kinds = new EnumMap<>(Kind.class);
        for (Kind kind : Kind.values()) {
            long n = kind == Kind.UNCLAIMED ? unclaimed.size() : chosen.stream().mapToLong(v -> v.count(kind)).sum();
            if (n > 0 || kind == show) kinds.put(kind, n);
        }
        model.addAttribute("organizations", all.stream().map(Venue::organization).toList());
        model.addAttribute("organizationId", organizationId);
        model.addAttribute("show", show);
        model.addAttribute("kinds", kinds);
        model.addAttribute("total", kinds.values().stream().mapToLong(Long::longValue).sum());
        model.addAttribute("venues", chosen.stream().map(v -> show == null ? v : v.only(show))
                .filter(v -> !v.cards().isEmpty()).toList());
        model.addAttribute("unclaimed", show == null || show == Kind.UNCLAIMED ? unclaimed : List.of());
    }

    @GetMapping("/{screenId}")
    public String edit(@PathVariable UUID screenId, Authentication auth, HttpServletRequest request,
                       HttpServletResponse response, Model model) {
        Screen screen = owned(screenId);
        UUID organizationId = screen.getOrganization().getId();
        context.requireMember(auth, organizationId);
        context.fillContext(auth, request, response, model);
        fillPermissions(model, auth, organizationId);
        Entry entry = dashboardService.entry(screen);
        model.addAttribute("entry", entry);
        if (context.isSuperAdmin(auth) && !screen.isDraft() && !screen.isAwaitingDevice()) {
            model.addAttribute("history", platformService.historyOf(entry));
        }
        model.addAttribute("activateUrl", activateUrl());
        return "admin/screens/edit";
    }

    @PostMapping("/{screenId}")
    public String save(@PathVariable UUID screenId, @RequestParam String name,
                       @RequestParam(required = false) String place, @RequestParam(required = false) String city,
                       @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime opensAt,
                       @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime closesAt,
                       @RequestParam(defaultValue = "LYING") ScreenMount mount, @RequestParam(required = false) String address,
                       Authentication auth, RedirectAttributes flash) {
        context.requireAny(auth, owned(screenId).getOrganization().getId(), Permission.SCREENS);
        try {
            screenService.register(screenId, new ScreenRegistration(name, place, city, opensAt, closesAt, mount, address));
            flash.addFlashAttribute("success", "TV salva.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/screens/" + screenId;
    }

    /** O aviso por e-mail de TV fora do ar. on ausente desliga. */
    @PostMapping("/alerts")
    public String changeAlerts(@RequestParam(defaultValue = "false") boolean on, @RequestParam(defaultValue = "10") int minutes,
                               @RequestParam(defaultValue = "") List<UUID> people, Authentication auth, HttpServletRequest request,
                               HttpServletResponse response, RedirectAttributes flash) {
        if (context.isSuperAdmin(auth)) {
            throw new AccessDeniedException("Quem liga o aviso é a organização.");
        }
        Organization org = context.resolveCurrentOrg(auth, request, response);
        context.requireAny(auth, org.getId(), Permission.SCREENS);
        try {
            alertService.change(org.getId(), auth.getName(), on ? minutes : null, people);
            flash.addFlashAttribute("success", on ? "Aviso salvo." : "Aviso desligado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/screens";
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

    /** A TV responde na hora em que perguntar o que mostrar, em até 4 segundos. */
    @PostMapping("/{screenId}/test")
    @ResponseBody
    public ResponseEntity<Void> test(@PathVariable UUID screenId, Authentication auth) {
        requireAdscreen(auth);
        screenTest.ask(owned(screenId).getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{screenId}/test")
    @ResponseBody
    public ResponseEntity<ScreenTest.Result> testResult(@PathVariable UUID screenId, Authentication auth) {
        requireAdscreen(auth);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(screenTest.result(screenId));
    }

    private void requireAdscreen(Authentication auth) {
        if (!context.isSuperAdmin(auth)) {
            throw new AccessDeniedException("Só quem administra o AdScreen testa as TVs.");
        }
    }

    /** O dono do local ou o AdScreen. A TV volta ao QR code, e o ponto fica livre. */
    @PostMapping("/{screenId}/release")
    public String release(@PathVariable UUID screenId, Authentication auth, RedirectAttributes flash) {
        UUID organizationId = owned(screenId).getOrganization().getId();
        boolean superAdmin = context.isSuperAdmin(auth);
        if (!superAdmin) {
            context.requireAny(auth, organizationId, Permission.SCREENS);
        }
        boolean expired = screenService.isExpired(screenId);
        screenService.release(screenId);
        flash.addFlashAttribute("success", "TV desativada. Ela voltou a mostrar o QR code" + (expired ? "." : " e a vaga está livre."));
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
            Screen screen = screenService.findById(screenId);
            boolean unpaid = screen.isDraft() || screenService.isExpired(screenId);
            screenService.delete(screenId);
            flash.addFlashAttribute("success", screen.getName() + " foi excluída."
                    + (superAdmin || unpaid ? "" : " A vaga dela já está paga: dá para ativar outra no lugar."));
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
