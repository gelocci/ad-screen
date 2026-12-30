package br.com.locci.adscreen.ad.entity;

import br.com.locci.adscreen.qr.Links;
import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;

import br.com.locci.adscreen.screen.entity.Transition;
import jakarta.persistence.*;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "ad")
public class Ad extends BaseAuditableEntity {

    private static final List<Integer> ITEM_SECONDS = List.of(3, 5, 8);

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

    /** Uma cor fora da lista, como #ff0088. Nula usa a de color. */
    @Column(name = "custom_color", length = 7)
    private String customColor;

    /** O desenho de fundo. Nulo usa o que o formato sempre teve. */
    @Enumerated(EnumType.STRING)
    @Column(name = "figure", length = 20)
    private AdFigure figure;

    /** Muda a cada foto nova, para a TV não reaproveitar a antiga. Nulo quando não há foto. */
    @Column(name = "image_version")
    private UUID imageVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 20)
    private AdFormat format;

    /** No preço gigante e na oferta relâmpago. */
    @Column(name = "price_cents")
    private Integer priceCents;

    /** O "de" da oferta relâmpago. */
    @Column(name = "old_price_cents")
    private Integer oldPriceCents;

    /** Fim da oferta relâmpago, na hora do relógio da loja. */
    @Column(name = "ends_at")
    private LocalDateTime endsAt;

    /** Para onde o QR code leva. */
    @Column(name = "link", length = 300)
    private String link;

    /** O dia que aparece no calendário do aviso. */
    @Column(name = "event_date")
    private LocalDate eventDate;

    /** Assuntos das notícias, separados por vírgula. Nulo passa todos. */
    @Column(name = "topics", length = 600)
    private String topics;

    /** Como este anúncio entra na tela. Nula segue a TV. */
    @Enumerated(EnumType.STRING)
    @Column(name = "transition", length = 20)
    private Transition transition;

    /** No cardápio, quanto tempo o destaque fica em cada produto. */
    @Column(name = "item_seconds")
    private Integer itemSeconds;

    /** No lugar da imagem em tela cheia. */
    @Column(name = "video_version")
    private UUID videoVersion;

    @Column(name = "video_seconds")
    private Integer videoSeconds;

    /** Só no anúncio animado. */
    @Embedded
    private AdMotion motion;

    /** Só no letreiro neon. */
    @Enumerated(EnumType.STRING)
    @Column(name = "neon", length = 20)
    private AdNeon neon;

    /** Feito para TV em pé. */
    @Column(name = "standing", nullable = false)
    private boolean standing;

    /** Só no formato livre. */
    @Column(name = "art")
    @Convert(converter = AdArtConverter.class)
    private AdArt art;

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

    public void changeLook(String customColor, AdFigure figure) {
        this.customColor = customColor == null || customColor.isBlank() ? null : AdArt.validColor(customColor);
        this.figure = figure;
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
        boolean priced = format == AdFormat.PRICE || format == AdFormat.FLASH || format == AdFormat.STAGE;
        if (priced && priceCents == null) {
            throw new IllegalArgumentException("Escreva o preço.");
        }
        // no anúncio animado o preço é um dos selos possíveis
        this.priceCents = priced || format == AdFormat.MOTION && priceCents != null ? validPrice(priceCents) : null;
        this.oldPriceCents = null;
        this.endsAt = null;
        this.link = null;
        this.eventDate = null;
        this.topics = null;
        this.itemSeconds = null;
        this.art = null;
        this.motion = null;
        this.neon = null;
        this.revision++;
    }

    public void updateOldPrice(Integer oldPriceCents) {
        if (oldPriceCents != null && validPrice(oldPriceCents) <= priceCents) {
            throw new IllegalArgumentException("O preço antigo precisa ser maior que o da oferta.");
        }
        this.oldPriceCents = oldPriceCents;
    }

    public void updateNeon(AdNeon neon) {
        this.neon = neon == null ? AdNeon.NONE : neon;
    }

    /** Até quando vai a contagem com fogos. */
    public void updateCountdown(LocalDateTime endsAt) {
        if (endsAt == null || isPast(endsAt)) {
            throw new IllegalArgumentException("Escolha até quando a contagem vai, de agora em diante.");
        }
        this.endsAt = endsAt;
    }

    public void updateFlash(Integer oldPriceCents, LocalDateTime endsAt) {
        updateOldPrice(oldPriceCents);
        if (endsAt == null || isPast(endsAt)) {
            throw new IllegalArgumentException("Escolha quando a oferta acaba, de agora em diante.");
        }
        this.endsAt = endsAt;
    }

    /** Quando o formato livre sai da TV. Nulo é sem prazo. */
    public void updateEnd(LocalDateTime endsAt) {
        if (endsAt != null && isPast(endsAt)) {
            throw new IllegalArgumentException("Escolha quando o anúncio sai da TV, de agora em diante.");
        }
        this.endsAt = endsAt;
    }

    // no Acre, o último lugar do país onde essa hora chega
    private static boolean isPast(LocalDateTime time) {
        return time.isBefore(LocalDateTime.now(ZoneId.of("America/Rio_Branco")));
    }

    public void changeTransition(Transition transition) {
        this.transition = transition;
    }

    public void changeStanding(boolean standing) {
        this.standing = standing;
    }

    /** O endereço que o QR code abre. Em branco, o anúncio fica sem QR code. */
    public void updateOptionalLink(String link) {
        this.link = Links.normalize(link);
    }

    public void updateLink(String link) {
        updateOptionalLink(link);
        if (this.link == null) {
            throw new IllegalArgumentException("Escreva o endereço que o QR code abre.");
        }
    }

    public void updateEventDate(LocalDate eventDate) {
        this.eventDate = eventDate;
    }

    public void updateTopics(Collection<String> chosen) {
        String joined = String.join(",", chosen);
        if (joined.length() > 600 || !chosen.stream().allMatch(id -> id.matches("[a-z0-9-]+"))) {
            throw new IllegalArgumentException("Escolha os assuntos da lista.");
        }
        this.topics = joined.isEmpty() ? null : joined;
    }

    /** Sem escolha, 3 segundos. */
    public void updateItemSeconds(Integer seconds) {
        if (seconds != null && !ITEM_SECONDS.contains(seconds)) {
            throw new IllegalArgumentException("Escolha o tempo em cada item.");
        }
        this.itemSeconds = seconds == null ? ITEM_SECONDS.getFirst() : seconds;
    }

    /** O tempo do vídeo ou o que o formato livre precisa, o maior; ou o de o destaque passar por todos os produtos do cardápio. Zero nos outros anúncios. */
    public int getRoundSeconds() {
        if (videoSeconds != null || art != null) {
            return Math.max(videoSeconds == null ? 0 : videoSeconds, art == null ? 0 : art.neededSeconds());
        }
        return itemSeconds == null ? 0 : itemSeconds * items.size();
    }

    public void updateMotion(AdMotion chosen) {
        AdMotion filled = (chosen == null ? new AdMotion(null, null, null, null) : chosen).filled();
        if (filled.effect() == AdMotion.Effect.PRICE && priceCents == null) {
            throw new IllegalArgumentException("Escreva o preço.");
        }
        this.motion = filled;
    }

    public void updateArt(AdArt art) {
        this.art = art;
    }

    public boolean hasEnded(LocalDateTime now) {
        return endsAt != null && !now.isBefore(endsAt);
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

    public void changeVideo(int seconds) {
        this.videoVersion = UUID.randomUUID();
        this.videoSeconds = seconds;
    }

    public void removeVideo() {
        this.videoVersion = null;
        this.videoSeconds = null;
    }

    /** Conferido depois de guardar ou tirar a foto. */
    public void requireContent() {
        if (art != null && art.hasVideo() && videoVersion == null) {
            throw new IllegalArgumentException("O vídeo não chegou. Coloque-o de novo.");
        }
        if (format.getMaxItems() > 0 && items.isEmpty()) {
            throw new IllegalArgumentException("Coloque pelo menos um produto.");
        }
        if (format == AdFormat.CAROUSEL) {
            items.stream().filter(i -> i.getImageVersion() == null).findFirst().ifPresent(i -> {
                throw new IllegalArgumentException("Falta a foto de " + i.getName() + ".");
            });
        }
        if ((format == AdFormat.MOTION || format == AdFormat.STAGE) && imageVersion == null) {
            throw new IllegalArgumentException("Envie a foto do anúncio.");
        }
        if ((format == AdFormat.IMAGE && videoVersion == null || format == AdFormat.PHOTO) && imageVersion == null) {
            throw new IllegalArgumentException(format == AdFormat.IMAGE ? "Envie a imagem ou o vídeo que vai ocupar a tela."
                    : "Envie a imagem que vai ocupar a tela.");
        }
    }

    public AdFormat getFormat() { return format; }
    public Integer getPriceCents() { return priceCents; }
    public Integer getOldPriceCents() { return oldPriceCents; }
    public LocalDateTime getEndsAt() { return endsAt; }
    public Transition getTransition() { return transition; }
    public boolean isStanding() { return standing; }
    public String getLink() { return link; }
    public List<String> getTopics() { return topics == null ? List.of() : List.of(topics.split(",")); }
    public AdMotion getMotion() { return motion; }
    public AdNeon getNeon() { return neon; }
    public AdArt getArt() { return art; }

    /** Mostra dados da empresa, que mudam sem nova aprovação: só passa nas TVs dela. */
    public boolean isInternal() {
        return format.isInternal() || art != null && art.shows(AdArt.What.BIRTHDAYS);
    }

    public LocalDate getEventDate() { return eventDate; }
    public Integer getItemSeconds() { return itemSeconds; }
    public List<AdItem> getItems() { return items; }
    public UUID getId() { return id; }
    public Organization getOrganization() { return organization; }
    public String getTitle() { return title; }
    public String getSubtitle() { return subtitle; }
    public String getBadge() { return badge; }
    public AdColor getColor() { return color; }
    public String getCustomColor() { return customColor; }
    public String getBackground() { return customColor == null ? color.getBackground() : customColor; }
    public String getInk() { return customColor == null ? color.getInk() : AdColor.inkOn(customColor); }
    public AdFigure getFigure() { return figure; }
    public UUID getVideoVersion() { return videoVersion; }
    public Integer getVideoSeconds() { return videoSeconds; }
    public UUID getImageVersion() { return imageVersion; }
}
