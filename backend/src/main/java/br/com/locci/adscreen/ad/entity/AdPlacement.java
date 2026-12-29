package br.com.locci.adscreen.ad.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.screen.entity.Screen;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "ad_placement")
public class AdPlacement extends BaseAuditableEntity {

    public static final int MIN_SECONDS = 4;
    public static final int MAX_SECONDS = 60;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "ad_id", nullable = false)
    private Ad ad;

    @ManyToOne(optional = false)
    @JoinColumn(name = "screen_id", nullable = false)
    private Screen screen;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PlacementStatus status;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds;

    @Column(name = "position", nullable = false)
    private int position;

    protected AdPlacement() {
    }

    public static AdPlacement create(Ad ad, Screen screen, int durationSeconds, int position) {
        AdPlacement placement = new AdPlacement();
        placement.id = UUID.randomUUID();
        placement.ad = ad;
        placement.screen = screen;
        placement.enabled = true;
        placement.position = position;
        placement.changeDuration(durationSeconds);
        placement.status = placement.isThirdParty() ? PlacementStatus.PENDING : PlacementStatus.APPROVED;
        return placement;
    }

    /** O anúncio é de uma organização diferente da dona da TV. */
    public boolean isThirdParty() {
        return screen.getOrganization() == null
                || !screen.getOrganization().getId().equals(ad.getOrganization().getId());
    }

    /** O conteúdo mudou: o local precisa olhar de novo. */
    public void contentChanged() {
        if (isThirdParty()) {
            status = PlacementStatus.PENDING;
        }
    }

    public void approve() { status = PlacementStatus.APPROVED; }
    public void reject() { status = PlacementStatus.REJECTED; }
    public void toggle() { enabled = !enabled; }
    public void moveTo(int position) { this.position = position; }

    public void changeDuration(int seconds) {
        if (seconds < MIN_SECONDS || seconds > MAX_SECONDS) {
            throw new IllegalArgumentException(
                    "O tempo na tela vai de " + MIN_SECONDS + " a " + MAX_SECONDS + " segundos.");
        }
        durationSeconds = seconds;
    }

    public UUID getId() { return id; }
    public Ad getAd() { return ad; }
    public Screen getScreen() { return screen; }
    public PlacementStatus getStatus() { return status; }
    public boolean isEnabled() { return enabled; }
    /** O cardápio e o vídeo passam sempre inteiros: ficam por uma ou mais voltas, sem parar no meio. */
    public int getDurationSeconds() {
        int round = ad.getRoundSeconds();
        if (ad.getArt() != null) {
            return Math.max(durationSeconds, round); // o quadro de fotos pode parar no meio da segunda volta
        }
        return round == 0 ? durationSeconds : round * Math.clamp(Math.ceilDiv(durationSeconds, round), 1, MAX_SECONDS / round);
    }
    public int getPosition() { return position; }
}
