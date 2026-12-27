package br.com.locci.adscreen.ad.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;

import jakarta.persistence.*;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "ad")
public class Ad extends BaseAuditableEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "title", nullable = false, length = 60)
    private String title;

    @Column(name = "subtitle", length = 90)
    private String subtitle;

    @Column(name = "badge", length = 24)
    private String badge;

    @Enumerated(EnumType.STRING)
    @Column(name = "color", nullable = false, length = 20)
    private AdColor color;

    /** Muda a cada foto nova, para a TV não reaproveitar a antiga. Nulo quando não há foto. */
    @Column(name = "image_version")
    private UUID imageVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 20)
    private AdFormat format;

    /** Só no preço gigante. */
    @Column(name = "price_cents")
    private Integer priceCents;

    /** Sobe a cada alteração. Garante que updated_at mude também quando só um produto mudou. */
    @Column(name = "revision", nullable = false)
    private int revision;

    @OneToMany(mappedBy = "ad", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @OrderBy("position")
    private List<AdItem> items = new ArrayList<>();

    protected Ad() {
    }

    public static Ad create(Organization organization) {
        Ad ad = new Ad();
        ad.id = UUID.randomUUID();
        ad.organization = organization;
        return ad;
    }

    public void update(AdFormat format, String title, String subtitle, String badge, AdColor color,
                       Integer priceCents) {
        if (format == null) {
            throw new IllegalArgumentException("Escolha um formato.");
        }
        this.format = format;
        this.title = required(title);
        this.subtitle = optional(subtitle, 90, "O texto de apoio");
        this.badge = optional(badge, 24, "O destaque");
        if (color == null) {
            throw new IllegalArgumentException("Escolha uma cor.");
        }
        this.color = color;
        if (format == AdFormat.PRICE && priceCents == null) {
            throw new IllegalArgumentException("Escreva o preço.");
        }
        this.priceCents = format == AdFormat.PRICE ? validPrice(priceCents) : null;
        this.revision++;
    }

    /** Reaproveita o produto de mesmo id, para a foto dele continuar. */
    public AdItem putItem(UUID itemId, int position, String name, Integer priceCents, String detail, String code) {
        String validName = optional(name, 28, "O nome do produto");
        if (validName == null) {
            throw new IllegalArgumentException("Falta o nome de um produto.");
        }
        if (priceCents == null) {
            throw new IllegalArgumentException("Falta o preço de " + validName + ".");
        }
        AdItem item = items.stream().filter(i -> i.getId().equals(itemId)).findFirst().orElseGet(() -> {
            AdItem created = new AdItem(this);
            items.add(created);
            return created;
        });
        item.update(position, validName, validPrice(priceCents),
                optional(detail, 12, "A unidade"), optional(code, 6, "O código"));
        return item;
    }

    public void keepOnly(Collection<AdItem> kept) {
        items.removeIf(i -> !kept.contains(i));
        items.sort(Comparator.comparingInt(AdItem::getPosition));
    }

    private static Integer validPrice(Integer cents) {
        if (cents < 1 || cents > 99_999_999) {
            throw new IllegalArgumentException("O preço vai de R$ 0,01 a R$ 999.999,99.");
        }
        return cents;
    }

    private static String required(String title) {
        String value = optional(title, 60, "O título");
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
    public void requireContent() {
        if (format.getMaxItems() > 0 && items.isEmpty()) {
            throw new IllegalArgumentException("Coloque pelo menos um produto.");
        }
        if (format == AdFormat.IMAGE && imageVersion == null) {
            throw new IllegalArgumentException("Envie a imagem que vai ocupar a tela.");
        }
    }

    public AdFormat getFormat() { return format; }
    public Integer getPriceCents() { return priceCents; }
    public List<AdItem> getItems() { return items; }
    public UUID getId() { return id; }
    public Organization getOrganization() { return organization; }
    public String getTitle() { return title; }
    public String getSubtitle() { return subtitle; }
    public String getBadge() { return badge; }
    public AdColor getColor() { return color; }
    public UUID getImageVersion() { return imageVersion; }
}
