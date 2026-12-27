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

    protected ScreenSignal() {
    }

    public boolean isLive(Instant now) {
        return seenAt.isAfter(now.minus(SILENCE));
    }

    public UUID getScreenId() { return screenId; }
    public Instant getSeenAt() { return seenAt; }
    public UUID getAdId() { return adId; }
}
