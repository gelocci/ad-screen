package br.com.locci.adscreen.screen.controller;

import br.com.locci.adscreen.screen.repository.ScreenSignalRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** A TV avisa que está ligada e o que tem na tela. Como em /tv, ela se identifica pelo cookie da ativação. */
@RestController
public class ScreenSignalController {

    private final ScreenSignalRepository signals;

    public ScreenSignalController(ScreenSignalRepository signals) {
        this.signals = signals;
    }

    @PostMapping("/tv/signal")
    public ResponseEntity<Void> signal(@CookieValue(name = "screenId", required = false) UUID screenId,
                                       @RequestParam(name = "ad", required = false) UUID adId) {
        boolean known = screenId != null && signals.record(screenId, adId == null ? null : adId.toString()) > 0;
        return ResponseEntity.status(known ? HttpStatus.NO_CONTENT : HttpStatus.GONE).build();
    }
}
