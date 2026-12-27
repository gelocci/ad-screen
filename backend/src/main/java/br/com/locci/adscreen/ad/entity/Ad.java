package br.com.locci.adscreen.ad.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "ad")
public class Ad extends BaseAuditableEntity {

    public static final int TITLE_MAX = 60;
    public static final int SUBTITLE_MAX = 90;
    public static final int BADGE_MAX = 24;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "title", nullable = false, length = TITLE_MAX)
    private String title;

    @Column(name = "subtitle", length = SUBTITLE_MAX)
    private String subtitle;

    @Column(name = "badge", length = BADGE_MAX)
    private String badge;

    @Enumerated(EnumType.STRING)
    @Column(name = "color", nullable = false, length = 20)
    private AdColor color;

    /** Muda a cada foto nova, para a TV não reaproveitar a antiga. Nulo quando não há foto. */
    @Column(name = "image_version")
    private UUID imageVersion;

    /** A foto ocupa a tela toda, e o título serve só para identificar o anúncio no painel. */
    @Column(name = "full_screen", nullable = false)
    private boolean fullScreen;

    protected Ad() {
    }

    public static Ad create(Organization organization, String title, String subtitle, String badge, AdColor color,
                            boolean fullScreen) {
        Ad ad = new Ad();
        ad.id = UUID.randomUUID();
        ad.organization = organization;
        ad.update(title, subtitle, badge, color, fullScreen);
        return ad;
    }

    public void update(String title, String subtitle, String badge, AdColor color, boolean fullScreen) {
        this.title = required(title);
        this.subtitle = optional(subtitle, SUBTITLE_MAX, "O texto de apoio");
        this.badge = optional(badge, BADGE_MAX, "O destaque");
        if (color == null) {
            throw new IllegalArgumentException("Escolha uma cor.");
        }
        this.color = color;
        this.fullScreen = fullScreen;
    }

    private static String required(String title) {
        String value = optional(title, TITLE_MAX, "O título");
        if (value == null) {
            throw new IllegalArgumentException("Escreva um título.");
        }
        return value;
    }

    private static String optional(String text, int max, String field) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip();
        if (value.length() > max) {
            throw new IllegalArgumentException(field + " pode ter no máximo " + max + " caracteres.");
        }
        return value;
    }

    public void changeImage() {
        this.imageVersion = UUID.randomUUID();
    }

    public void removeImage() {
        this.imageVersion = null;
    }

    /** Conferido depois de guardar ou tirar a foto. */
    public void requireImageIfFullScreen() {
        if (fullScreen && imageVersion == null) {
            throw new IllegalArgumentException("Envie a imagem que vai ocupar a tela.");
        }
    }

    public boolean isFullScreen() { return fullScreen; }
    public UUID getId() { return id; }
    public Organization getOrganization() { return organization; }
    public String getTitle() { return title; }
    public String getSubtitle() { return subtitle; }
    public String getBadge() { return badge; }
    public AdColor getColor() { return color; }
    public UUID getImageVersion() { return imageVersion; }
}
