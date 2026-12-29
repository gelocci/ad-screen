package br.com.locci.adscreen.screen.controller;

import br.com.locci.adscreen.monitor.SignalService;
import br.com.locci.adscreen.monitor.SignalService.Signal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A TV avisa que está ligada e o que tem na tela. Como em /tv, ela se identifica pelo cookie da ativação. */
@RestController
public class ScreenSignalController {

    private static final int MAX_ADS = 200;

    private final SignalService signals;

    public ScreenSignalController(SignalService signals) {
        this.signals = signals;
    }

    /** plays: "id do anúncio:vezes", separados por vírgula. */
    @PostMapping("/tv/signal")
    public ResponseEntity<Void> signal(@CookieValue(name = "screenId", required = false) UUID screenId,
                                       @RequestParam(name = "ad", required = false) UUID adId,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) Long up,
                                       @RequestParam(defaultValue = "false") boolean closed,
                                       @RequestParam(defaultValue = "0") int failed,
                                       @RequestParam(defaultValue = "0") int refused,
                                       @RequestParam(required = false) Integer trip,
                                       @RequestParam(required = false) String size,
                                       @RequestParam(defaultValue = "") String plays,
                                       @RequestHeader(name = "User-Agent", required = false) String browser) {
        boolean known = screenId != null && signals.record(screenId,
                new Signal(adId, page, up, closed, failed, refused, trip, size, browser, count(plays)));
        return ResponseEntity.status(known ? HttpStatus.NO_CONTENT : HttpStatus.GONE).build();
    }

    private static Map<UUID, Integer> count(String plays) {
        Map<UUID, Integer> times = new HashMap<>();
        for (String play : plays.split(",", MAX_ADS)) {
            int colon = play.indexOf(':');
            if (colon < 0) continue;
            try {
                times.merge(UUID.fromString(play.substring(0, colon)), Integer.parseInt(play.substring(colon + 1)), Integer::sum);
            } catch (IllegalArgumentException e) {
                // um pedaço estragado não vale perder o sinal
            }
        }
        return times;
    }
}
