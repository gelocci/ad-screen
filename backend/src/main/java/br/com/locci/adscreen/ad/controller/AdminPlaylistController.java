package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.service.AdPreviews;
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
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/** Programação e aparência de uma TV. */
@Controller
@RequestMapping({"/admin/screens/{screenId}", "/platform/screens/{screenId}"})
public class AdminPlaylistController {

    private final AdService adService;
    private final ScreenService screenService;
    private final AdminContextService context;
    private final WeatherService weatherService;
    private final AdPreviews adPreviews;

    public AdminPlaylistController(AdService adService, ScreenService screenService, AdminContextService context,
                                   WeatherService weatherService, AdPreviews adPreviews) {
        this.adPreviews = adPreviews;
        this.weatherService = weatherService;
        this.adService = adService;
        this.screenService = screenService;
        this.context = context;
    }

    @GetMapping("/ads")
    public String playlist(@PathVariable UUID screenId, Authentication auth, HttpServletRequest request,
                           HttpServletResponse response, Model model) {
        UUID organizationId = organizationOf(screenId);
        context.requireMember(auth, organizationId);
        context.fillContext(auth, request, response, model);
        model.addAttribute("screen", screenService.findById(screenId));
        model.addAttribute("weatherOn", weatherService.isOn());
        model.addAttribute("canEdit", context.canEdit(auth, organizationId));
        model.addAttribute("venueManager", context.can(auth, organizationId, Permission.SCREENS));
        model.addAttribute("layouts", ScreenLayout.values());
        model.addAttribute("feeds", adPreviews.feeds(null, organizationId));
        model.addAttribute("footers", ScreenFooter.values());
        model.addAttribute("transitions", Transition.values());
        model.addAttribute("playlist", adService.playlistForManagement(screenId));
        return "admin/screens/playlist";
    }

    @PostMapping("/ads")
    public String configure(@PathVariable UUID screenId,
                            @RequestParam(required = false) Transition transition,
                            @RequestParam(defaultValue = "NONE") ScreenFooter footer,
                            @RequestParam(defaultValue = "SINGLE") ScreenLayout layout,
                            @RequestParam(required = false) String columnText,
                            @RequestParam(required = false) String columnLink,
                            @RequestParam(defaultValue = "false") boolean columnLogo,
                            @RequestParam(required = false) MultipartFile logo,
                            @RequestParam(defaultValue = "false") boolean columnForecast,
                            @RequestParam(required = false) String ticker,
                            @RequestParam(required = false) String storeHours,
                            @RequestParam(required = false) String storeContact,
                            @RequestParam(required = false) List<String> stripShows,
                            @RequestParam(required = false) String stripText,
                            @RequestParam(required = false) String stripApi,
                            @RequestParam(defaultValue = "5") int stripEvery,
                            @RequestParam(defaultValue = "false") boolean stripStill,
                            Authentication auth, RedirectAttributes flash) throws IOException {
        context.requireAny(auth, organizationOf(screenId), Permission.SCREENS);
        try {
            screenService.configure(screenId, new ScreenSettings(transition, layout,
                    columnText, columnLink, columnLogo, AdForm.bytes(logo), columnForecast, footer, ticker, storeHours, storeContact,
                    new ScreenSettings.Strip(stripShows, stripText, stripApi, stripEvery, stripStill)));
            flash.addFlashAttribute("success", "Aparência salva.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/screens/" + screenId + "/ads";
    }

    @GetMapping("/logo")
    public ResponseEntity<byte[]> logo(@PathVariable UUID screenId, Authentication auth) {
        context.requireMember(auth, organizationOf(screenId));
        return AdImageResponse.ofLogo(screenService.findLogo(screenId));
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
        return "redirect:/admin/screens/" + screenId + "/ads";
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
