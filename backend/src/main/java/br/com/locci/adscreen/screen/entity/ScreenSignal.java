package br.com.locci.adscreen.screen.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** O último sinal de uma TV ligada. Ela avisa a cada 15 segundos e a cada troca de anúncio. */
@Entity
@Table(name = "screen_signal")
public class ScreenSignal {

    /** Folga para uma internet ruim ou uma atualização do sistema. */
    private static final Duration SILENCE = Duration.ofMinutes(2);

    @Id
    @Column(name = "screen_id", nullable = false, updatable = false)
    private UUID screenId;

    @Column(name = "seen_at", nullable = false)
    private Instant seenAt;

    /** O que a TV disse que está na tela. Pode ser um anúncio que já saiu da programação. */
    @Column(name = "ad_id")
    private UUID adId;

    @Column(name = "shown_since")
    private Instant shownSince;

    /** Quando a página da TV foi aberta. */
    @Column(name = "opened_at")
    private Instant openedAt;

    @Column(name = "browser", length = 300)
    private String browser;

    @Column(name = "size", length = 20)
    private String size;

    @Column(name = "trip_ms")
    private Integer tripMs;

    /** Quando a organização foi avisada de que ela saiu do ar. Volta a ser nulo no próximo sinal. */
    @Column(name = "alerted_at")
    private Instant alertedAt;

    protected ScreenSignal() {
    }

    public boolean isLive(Instant now) {
        return seenAt.isAfter(now.minus(SILENCE));
    }

    public UUID getScreenId() { return screenId; }
    public Instant getSeenAt() { return seenAt; }
    public UUID getAdId() { return adId; }
    public Instant getShownSince() { return shownSince; }
    public Instant getOpenedAt() { return openedAt; }
    public String getBrowser() { return browser; }
    public String getSize() { return size; }
    public Integer getTripMs() { return tripMs; }
    public Instant getAlertedAt() { return alertedAt; }
}
