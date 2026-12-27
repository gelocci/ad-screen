package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.ad.service.AdView;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.qr.QrCode;
import br.com.locci.adscreen.screen.entity.ScreenFooter;
import br.com.locci.adscreen.screen.entity.ScreenLayout;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** O que roda na TV. Ela se identifica pelo cookie criado na ativação, sem login. */
@Controller
@RequestMapping("/tv")
public class TvController {

    private static final List<String> DAYS = List.of("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom");

    private final ScreenService screenService;
    private final AdService adService;
    private final Cities cities;
    private final WeatherService weatherService;
    private final PlayerVersion version;

    public TvController(ScreenService screenService, AdService adService, Cities cities, WeatherService weatherService,
                        PlayerVersion version) {
        this.version = version;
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
     * O que muda o tempo todo, fora da programação para ela não recomeçar.
     * version muda a cada versão do sistema, e a TV recarrega a página.
     * clock é a hora do local em milissegundos, para a TV ler como UTC: o relógio dela pode estar errado.
     */
    public record Info(String version, long clock, String city, Integer temperature, String icon, List<Forecast> forecast,
                       Column column, Footer footer) {
    }

    public record Forecast(String day, int high, int low, String icon) {
    }

    /** Nulo quando a tela não tem coluna. O QR code é opcional. */
    public record Column(String text, QrCode qr) {
    }

    /** Nulo quando a tela não tem rodapé. */
    public record Footer(ScreenFooter kind, List<String> phrases, String store, String hours, String contact) {
    }

    /** columns: quantos anúncios aparecem lado a lado. */
    public record Playlist(String transition, int columns, List<Slide> slides) {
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
                        .body(new Playlist(s.getTransition().getCssClass(),
                                s.getLayout() == ScreenLayout.DOUBLE ? 2 : 1, slides(s))))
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
        ZonedDateTime now = now(screen);
        long clock = now.toInstant().toEpochMilli() + now.getOffset().getTotalSeconds() * 1000L;
        Weather weather = city == null ? null : weatherService.now(city).orElse(null);
        return new Info(version.get(), clock, city == null ? null : city.name(),
                weather == null ? null : weather.temperature(), weather == null ? null : weather.icon(),
                weather == null ? List.of() : forecast(weather, now.toLocalDate()), column(screen), footer(screen));
    }

    private static List<Forecast> forecast(Weather weather, LocalDate today) {
        return weather.days().stream().filter(d -> d.date().isAfter(today)).limit(4)
                .map(d -> new Forecast(DAYS.get(d.date().getDayOfWeek().getValue() - 1), d.high(), d.low(), d.icon()))
                .toList();
    }

    private static Column column(Screen screen) {
        return screen.getLayout() != ScreenLayout.COLUMN ? null : new Column(screen.getColumnText(),
                screen.getColumnLink() == null ? null : QrCode.of(screen.getColumnLink()));
    }

    private static Footer footer(Screen screen) {
        return screen.getFooter() == ScreenFooter.NONE ? null : new Footer(screen.getFooter(),
                screen.getTicker() == null ? List.of() : screen.getTicker().lines().toList(),
                screen.getOrganization().getName(), screen.getStoreHours(), screen.getStoreContact());
    }

    private ZonedDateTime now(Screen screen) {
        return ZonedDateTime.now(cities.find(screen.getCity()).map(City::zone).orElse(ZoneId.of("America/Sao_Paulo")));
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
        if (screen.getStatus() != ScreenStatus.ACTIVE) {
            return List.of();
        }
        LocalDateTime now = now(screen).toLocalDateTime();
        return adService.playlist(screen.getId()).stream().filter(p -> !p.getAd().hasEnded(now)).map(Slide::of).toList();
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
