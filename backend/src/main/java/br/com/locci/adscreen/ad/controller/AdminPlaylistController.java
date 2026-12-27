package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenFooter;
import br.com.locci.adscreen.screen.entity.ScreenLayout;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.screen.service.ScreenSettings;
import br.com.locci.adscreen.weather.WeatherService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.UUID;

/** Programação de uma TV. */
@Controller
@RequestMapping({"/admin/screens/{screenId}", "/platform/screens/{screenId}"})
public class AdminPlaylistController {

    private final AdService adService;
    private final ScreenService screenService;
    private final AdminContextService context;
    private final WeatherService weatherService;

    public AdminPlaylistController(AdService adService, ScreenService screenService, AdminContextService context,
                                   WeatherService weatherService) {
        this.weatherService = weatherService;
        this.adService = adService;
        this.screenService = screenService;
        this.context = context;
    }

    @GetMapping
    public String playlist(@PathVariable UUID screenId, Authentication auth, HttpServletRequest request,
                           HttpServletResponse response, Model model) {
        UUID organizationId = organizationOf(screenId);
        context.requireMember(auth, organizationId);
        context.fillContext(auth, request, response, model);
        model.addAttribute("screen", screenService.findById(screenId));
        model.addAttribute("weatherOn", weatherService.isOn());
        model.addAttribute("canEdit", context.canEdit(auth, organizationId));
        model.addAttribute("venueManager", context.isVenueManager(auth, organizationId));
        model.addAttribute("layouts", ScreenLayout.values());
        model.addAttribute("footers", ScreenFooter.values());
        model.addAttribute("transitions", Transition.values());
        model.addAttribute("playlist", adService.playlistForManagement(screenId));
        return "admin/screens/playlist";
    }

    @PostMapping
    public String configure(@PathVariable UUID screenId, @RequestParam String name,
                            @RequestParam(defaultValue = "false") boolean acceptsThirdParty,
                            @RequestParam(required = false) Transition transition,
                            @RequestParam(defaultValue = "NONE") ScreenFooter footer,
                            @RequestParam(required = false) String city,
                            @RequestParam(defaultValue = "SINGLE") ScreenLayout layout,
                            @RequestParam(required = false) String columnText,
                            @RequestParam(required = false) String columnLink,
                            @RequestParam(required = false) String ticker,
                            @RequestParam(required = false) String storeHours,
                            @RequestParam(required = false) String storeContact,
                            Authentication auth, RedirectAttributes flash) {
        context.requireVenueManager(auth, organizationOf(screenId));
        try {
            screenService.configure(screenId, new ScreenSettings(name, acceptsThirdParty, transition, city, layout,
                    columnText, columnLink, footer, ticker, storeHours, storeContact));
            flash.addFlashAttribute("success", "TV atualizada.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/screens/" + screenId;
    }

    /** O dono do local ou o AdScreen. */
    @PostMapping("/release")
    public String release(@PathVariable UUID screenId, Authentication auth, RedirectAttributes flash) {
        UUID organizationId = organizationOf(screenId);
        if (!context.isSuperAdmin(auth)) {
            context.requireVenueManager(auth, organizationId);
        }
        screenService.release(screenId);
        flash.addFlashAttribute("success", "TV desativada. Ela voltou a mostrar o QR code e a vaga está livre.");
        return context.isSuperAdmin(auth) ? "redirect:/platform/organizations/" + organizationId : "redirect:/admin/screens";
    }

    @PostMapping("/placements/{placementId}")
    public String change(@PathVariable UUID screenId, @PathVariable UUID placementId, @RequestParam String action,
                         @RequestParam(defaultValue = "0") int seconds, Authentication auth, RedirectAttributes flash) {
        context.requireEditor(auth, organizationOf(screenId));
        AdPlacement placement = adService.findPlacement(placementId);
        if (!placement.getScreen().getId().equals(screenId)) {
            throw new AccessDeniedException("Esta exibição é de outra TV.");
        }
        try {
            switch (action) {
                case "up" -> adService.moveUp(placementId);
                case "toggle" -> adService.toggle(placementId);
                case "duration" -> adService.changeDuration(placementId, seconds);
                // anúncio de fora fica como recusado, para o anunciante saber
                case "remove" -> {
                    if (placement.isThirdParty()) adService.reject(placementId);
                    else adService.removePlacement(placementId);
                }
                default -> throw new IllegalArgumentException("Ação desconhecida.");
            }
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/screens/" + screenId;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public void unknownScreen(HttpServletResponse response) throws IOException {
        response.sendError(HttpStatus.NOT_FOUND.value());
    }

    private UUID organizationOf(UUID screenId) {
        Screen screen = screenService.findById(screenId);
        if (screen.getOrganization() == null) {
            throw new AccessDeniedException("Esta TV ainda não foi ativada.");
        }
        return screen.getOrganization().getId();
    }
}
