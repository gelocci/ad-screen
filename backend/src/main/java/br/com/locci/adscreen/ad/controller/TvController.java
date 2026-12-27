package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.service.ScreenService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** O que roda na TV. Ela se identifica pelo cookie criado na ativação, sem login. */
@Controller
@RequestMapping("/tv")
public class TvController {

    private final ScreenService screenService;
    private final AdService adService;

    public TvController(ScreenService screenService, AdService adService) {
        this.screenService = screenService;
        this.adService = adService;
    }

    public record Slide(String title, String subtitle, String badge, String background, String ink,
                        String image, boolean fullScreen, int seconds) {

        static Slide of(AdPlacement placement) {
            Ad ad = placement.getAd();
            return new Slide(ad.getTitle(), ad.getSubtitle(), ad.getBadge(),
                    ad.getColor().getBackground(), ad.getColor().getInk(),
                    ad.getImageVersion() == null ? null : "/tv/ads/" + ad.getId() + "/image?v=" + ad.getImageVersion(),
                    ad.isFullScreen(), placement.getDurationSeconds());
        }
    }

    public record Playlist(String transition, List<Slide> slides) {
    }

    @GetMapping
    public String player(@CookieValue(name = "screenId", required = false) String screenId, Model model) {
        Optional<Screen> screen = pairedScreen(screenId);
        if (screen.isEmpty()) {
            return "redirect:/activate";
        }
        model.addAttribute("screenName", screen.get().getName());
        return "tv/player";
    }

    @GetMapping("/playlist")
    @ResponseBody
    public ResponseEntity<Playlist> playlist(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .body(new Playlist(s.getTransition().getCssClass(), slides(s))))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    @GetMapping("/ads/{adId}/image")
    public ResponseEntity<byte[]> image(@PathVariable UUID adId,
                                        @CookieValue(name = "screenId", required = false) String screenId) {
        boolean onThisScreen = pairedScreen(screenId)
                .map(s -> adService.playlist(s.getId()).stream().anyMatch(p -> p.getAd().getId().equals(adId)))
                .orElse(false);
        return onThisScreen ? AdImageResponse.of(adService.findImage(adId)) : ResponseEntity.notFound().build();
    }

    private List<Slide> slides(Screen screen) {
        return screen.getStatus() == ScreenStatus.ACTIVE
                ? adService.playlist(screen.getId()).stream().map(Slide::of).toList()
                : List.of();
    }

    private Optional<Screen> pairedScreen(String cookie) {
        if (cookie == null) {
            return Optional.empty();
        }
        try {
            Screen screen = screenService.findById(UUID.fromString(cookie));
            return screen.getOrganization() != null ? Optional.of(screen) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
