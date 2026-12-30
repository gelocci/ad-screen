package br.com.locci.adscreen.organization.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import jakarta.persistence.*;

import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "organization")
public class Organization extends BaseAuditableEntity {

    public static final List<Integer> ALERT_MINUTES = List.of(10, 30, 60);

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "slug", nullable = false, unique = true, length = 100)
    private String slug;

    @Column(name = "active", nullable = false)
    private Boolean active;

    /** Quantas TVs o dono do AdScreen habilitou para este estabelecimento. */
    @Column(name = "screen_limit", nullable = false)
    private int screenLimit;

    /** Nulo quando não há logo. Muda a cada troca, para as TVs buscarem o novo. */
    @Column(name = "logo_version")
    private UUID logoVersion;

    /** Depois de quantos minutos fora do ar uma TV vira aviso por e-mail. Nulo quando o aviso está desligado. */
    @Column(name = "alert_minutes")
    private Integer alertMinutes;

    /** Serviço à parte: o trânsito por região nos anúncios. */
    @Column(name = "road_traffic", nullable = false)
    private boolean roadTraffic;

    @Column(name = "premium_ads", nullable = false)
    private boolean premiumAds;

    /** Serviço à parte: as avaliações do Google nos anúncios. */
    @Column(name = "google_reviews", nullable = false)
    private boolean googleReviews;

    protected Organization() {
    }

    public static Organization create(final String name, final String slug) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Organization name is required.");
        }
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("Organization slug is required.");
        }

        Organization organization = new Organization();
        organization.id = UUID.randomUUID();
        organization.name = name;
        organization.slug = slug;
        organization.active = Boolean.TRUE;
        return organization;
    }

    public void rename(final String name) {
        if (name == null || name.isBlank() || name.strip().length() > 100) {
            throw new IllegalArgumentException("Dê um nome de até 100 caracteres.");
        }
        this.name = name.strip();
    }

    public void changeScreenLimit(final int screenLimit) {
        requireValidLimit(screenLimit);
        this.screenLimit = screenLimit;
    }

    public static void requireValidLimit(final int screenLimit) {
        if (screenLimit < 0 || screenLimit > 500) {
            throw new IllegalArgumentException("A quantidade de TVs vai de 0 a 500.");
        }
    }

    /** Nulo desliga. */
    public void alertAfter(final Integer minutes) {
        if (minutes != null && !ALERT_MINUTES.contains(minutes)) {
            throw new IllegalArgumentException("Escolha um dos tempos da lista.");
        }
        this.alertMinutes = minutes;
    }

    public void allowRoadTraffic(final boolean allowed) {
        this.roadTraffic = allowed;
    }

    public void allowPremiumAds(final boolean allowed) {
        this.premiumAds = allowed;
    }

    public void allowGoogleReviews(final boolean allowed) {
        this.googleReviews = allowed;
    }

    public boolean isGoogleReviews() {
        return googleReviews;
    }

    public boolean isPremiumAds() {
        return premiumAds;
    }

    public boolean isRoadTraffic() {
        return roadTraffic;
    }

    public Integer getAlertMinutes() {
        return alertMinutes;
    }

    public void changeLogo() {
        this.logoVersion = UUID.randomUUID();
    }

    public UUID getLogoVersion() {
        return logoVersion;
    }

    public int getScreenLimit() {
        return screenLimit;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public Boolean getActive() {
        return active;
    }
}
