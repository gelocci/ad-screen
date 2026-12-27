package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.ad.service.AdView;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenFooter;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.weather.Cities;
import br.com.locci.adscreen.weather.City;
import br.com.locci.adscreen.weather.WeatherService;
import br.com.locci.adscreen.weather.WeatherService.Weather;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** O que roda na TV. Ela se identifica pelo cookie criado na ativação, sem login. */
@Controller
@RequestMapping("/tv")
public class TvController {

    private final ScreenService screenService;
    private final AdService adService;
    private final Cities cities;
    private final WeatherService weatherService;

    public TvController(ScreenService screenService, AdService adService, Cities cities, WeatherService weatherService) {
        this.cities = cities;
        this.weatherService = weatherService;
        this.screenService = screenService;
        this.adService = adService;
    }

    /** O anúncio e quantos segundos ele fica. */
    public record Slide(@JsonUnwrapped AdView ad, int seconds) {

        static Slide of(AdPlacement placement) {
            return new Slide(AdView.of(placement.getAd(), "/tv/ads"), placement.getDurationSeconds());
        }
    }

    /**
     * O rodapé, fora da programação porque muda o tempo todo.
     * clock é a hora do local em milissegundos, para a TV ler como UTC: o relógio dela pode estar errado.
     */
    public record Info(boolean footer, long clock, String city, Integer temperature, String icon) {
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

    @GetMapping("/info")
    @ResponseBody
    public ResponseEntity<Info> info(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(info(s)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    private Info info(Screen screen) {
        City city = cities.find(screen.getCity()).orElse(null);
        ZonedDateTime now = ZonedDateTime.now(city == null ? ZoneId.of("America/Sao_Paulo") : city.zone());
        long clock = now.toInstant().toEpochMilli() + now.getOffset().getTotalSeconds() * 1000L;
        boolean footer = screen.getFooter() == ScreenFooter.INFO;
        Weather weather = footer && city != null ? weatherService.now(city).orElse(null) : null;
        return new Info(footer, clock, city == null ? null : city.name(),
                weather == null ? null : weather.temperature(), weather == null ? null : weather.icon());
    }

    @GetMapping("/ads/{adId}/image")
    public ResponseEntity<byte[]> image(@PathVariable UUID adId,
                                        @CookieValue(name = "screenId", required = false) String screenId) {
        return isOnScreen(adId, screenId) ? AdImageResponse.of(adService.findImage(adId)) : ResponseEntity.notFound().build();
    }

    @GetMapping("/ads/{adId}/items/{itemId}/image")
    public ResponseEntity<byte[]> itemImage(@PathVariable UUID adId, @PathVariable UUID itemId,
                                            @CookieValue(name = "screenId", required = false) String screenId) {
        return isOnScreen(adId, screenId)
                ? AdImageResponse.ofItem(adService.findItemImage(adId, itemId)) : ResponseEntity.notFound().build();
    }

    private boolean isOnScreen(UUID adId, String screenId) {
        return pairedScreen(screenId)
                .map(s -> adService.playlist(s.getId()).stream().anyMatch(p -> p.getAd().getId().equals(adId)))
                .orElse(false);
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
