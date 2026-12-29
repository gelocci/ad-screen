package br.com.locci.adscreen.screen.entity;

import br.com.locci.adscreen.ad.entity.AdArt;
import br.com.locci.adscreen.qr.Links;
import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "screen")
public class Screen extends BaseAuditableEntity {

    private static final List<String> STRIP_ORDER = List.of("TEXT", "CLOCK", "NEWS", "MARKET", "HOLIDAYS", "BIRTHDAYS", "PHRASE", "TRIVIA", "HISTORY");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private ScreenStatus status;

    /** A TV aparece para anunciantes de outras organizações, que dependem de aprovação. */
    @Column(name = "accepts_third_party", nullable = false)
    private boolean acceptsThirdParty;

    @Enumerated(EnumType.STRING)
    @Column(name = "transition", nullable = false, length = 20)
    private Transition transition;

    /** Ligado, a TV muda de transição a cada anúncio, e transition não vale. */
    @Column(name = "vary_transition", nullable = false)
    private boolean varyTransition;

    @Enumerated(EnumType.STRING)
    @Column(name = "footer", nullable = false, length = 20)
    private ScreenFooter footer;

    @Enumerated(EnumType.STRING)
    @Column(name = "layout", nullable = false, length = 20)
    private ScreenLayout layout;

    /** O QR code da coluna é opcional. */
    @Column(name = "column_text", length = 40)
    private String columnText;

    @Column(name = "column_link", length = 300)
    private String columnLink;

    @Column(name = "column_logo", nullable = false)
    private boolean columnLogo;

    @Column(name = "column_forecast", nullable = false)
    private boolean columnForecast;

    /** Uma frase por linha. */
    @Column(name = "ticker", length = 400)
    private String ticker;

    @Column(name = "store_hours", length = 40)
    private String storeHours;

    @Column(name = "store_contact", length = 30)
    private String storeContact;

    /** O que passa no rodapé livre, separado por vírgula, na ordem de STRIP_ORDER. */
    @Column(name = "strip_shows", length = 100)
    private String stripShows;

    @Column(name = "strip_text", length = 400)
    private String stripText;

    @Column(name = "strip_api", length = 300)
    private String stripApi;

    @Column(name = "strip_every")
    private Integer stripEvery;

    @Column(name = "strip_still", nullable = false)
    private boolean stripStill;

    /** "Campinas, SP". Dá o tempo e o fuso da TV. */
    @Column(name = "city", length = 80)
    private String city;

    /** "Avenida Exemplo, 100". A partida do trânsito por região. */
    @Column(name = "address", length = 160)
    private String address;

    /** Nulo quando a TV passa sozinha. */
    @ManyToOne
    @JoinColumn(name = "wall_id")
    private Wall wall;

    @Column(name = "wall_position")
    private Integer wallPosition;

    /** Onde ela está na loja: "Atrás do balcão". */
    @Column(name = "place", length = 60)
    private String place;

    /** O número dela no estabelecimento, para a pessoa saber qual é qual. Nulo enquanto a TV não tem dono. */
    @Column(name = "number")
    private Integer number;

    /** Fora do horário a tela fica preta. Os dois são nulos quando ela passa anúncios o tempo todo. */
    @Column(name = "opens_at")
    private LocalTime opensAt;

    @Column(name = "closes_at")
    private LocalTime closesAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "mount", nullable = false, length = 20)
    private ScreenMount mount;

    /** Até quando ela mostra o número na tela. */
    @Column(name = "identify_until")
    private Instant identifyUntil;

    /** Cadastrada no painel, mas nenhum aparelho leu o QR code ainda. */
    @Column(name = "awaiting_device", nullable = false)
    private boolean awaitingDevice;

    protected Screen() {}

    public static Screen create(final String name, final String description) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Screen name is required.");
        }

        Screen screen = new Screen();
        screen.id = UUID.randomUUID();
        screen.name = name;
        screen.description = description;
        screen.status = ScreenStatus.PENDING;
        screen.changeTransition(null);
        screen.footer = ScreenFooter.NONE;
        screen.layout = ScreenLayout.SINGLE;
        screen.mount = ScreenMount.LYING;
        return screen;
    }

    /** Entra na lista do estabelecimento sem ocupar ponto: falta ativar, e depois ligar o aparelho. */
    public void enroll(final Organization organization, final int number) {
        this.organization = organization;
        this.number = number;
        this.status = ScreenStatus.INACTIVE;
        this.awaitingDevice = true;
    }

    public void activate() {
        this.status = ScreenStatus.ACTIVE;
    }

    /** Cadastrada, mas ainda não ativada. */
    public boolean isDraft() {
        return status == ScreenStatus.INACTIVE;
    }

    public boolean isAwaitingDevice() {
        return awaitingDevice;
    }

    public void assignOrganization(final Organization organization, final int number) {
        this.organization = organization;
        this.number = number;

        if (this.status == ScreenStatus.PENDING) {
            this.status = ScreenStatus.ACTIVE;
        }
    }

    /** Volta a ser uma TV sem dono: ela mostra o QR code de novo. */
    public void release() {
        this.organization = null;
        this.status = ScreenStatus.PENDING;
        this.acceptsThirdParty = false;
        changeTransition(null);
        this.layout = ScreenLayout.SINGLE;
        this.columnText = null;
        this.columnLink = null;
        this.columnLogo = false;
        this.columnForecast = false;
        this.ticker = null;
        this.stripShows = null;
        this.stripText = null;
        this.stripApi = null;
        this.stripEvery = null;
        this.stripStill = false;
        this.storeHours = null;
        this.storeContact = null;
        this.footer = ScreenFooter.NONE;
        this.city = null;
        this.address = null;
        this.place = null;
        this.number = null;
        this.opensAt = null;
        this.closesAt = null;
        this.mount = ScreenMount.LYING;
        this.identifyUntil = null;
        this.awaitingDevice = false;
    }

    /** Copia o cadastro e a aparência de outra TV. O número e o painel ficam com quem troca o aparelho. */
    public void copySettingsFrom(final Screen other) {
        this.name = other.name;
        this.description = other.description;
        this.acceptsThirdParty = other.acceptsThirdParty;
        this.transition = other.transition;
        this.varyTransition = other.varyTransition;
        this.footer = other.footer;
        this.layout = other.layout;
        this.columnText = other.columnText;
        this.columnLink = other.columnLink;
        this.columnLogo = other.columnLogo;
        this.columnForecast = other.columnForecast;
        this.ticker = other.ticker;
        this.stripShows = other.stripShows;
        this.stripText = other.stripText;
        this.stripApi = other.stripApi;
        this.stripEvery = other.stripEvery;
        this.stripStill = other.stripStill;
        this.storeHours = other.storeHours;
        this.storeContact = other.storeContact;
        this.city = other.city;
        this.address = other.address;
        this.place = other.place;
        this.opensAt = other.opensAt;
        this.closesAt = other.closesAt;
        this.mount = other.mount;
    }

    public void joinWall(final Wall wall, final int position) {
        this.wall = wall;
        this.wallPosition = position;
    }

    public void leaveWall() {
        this.wall = null;
        this.wallPosition = null;
    }

    public Wall getWall() {
        return wall;
    }

    public Integer getWallPosition() {
        return wallPosition;
    }

    /** O número que a TV mostra enquanto o painel é montado. */
    public Integer getWallNumber() {
        return wallPosition == null ? null : wallPosition + 1;
    }

    /** Está em um painel e passa a programação de outra TV. */
    public boolean isFollower() {
        return wall != null && !wall.getLeadScreenId().equals(id);
    }

    /** Onde um anúncio colocado nesta TV aparece: no painel inteiro ou só nela. */
    public String getPlaceName() {
        return wall == null ? name : wall.getName();
    }

    public void rename(final String name) {
        if (name == null || name.isBlank() || name.strip().length() > 60) {
            throw new IllegalArgumentException("Dê um nome de até 60 caracteres para a TV.");
        }
        this.name = name.strip();
    }

    public void configure(final String name, final boolean acceptsThirdParty, final Transition transition) {
        rename(name);
        this.acceptsThirdParty = acceptsThirdParty;
        changeTransition(transition);
    }

    public void locate(final String place, final String city) {
        if (city == null && footer == ScreenFooter.FORECAST) {
            throw new IllegalArgumentException("O rodapé desta TV mostra a previsão do tempo, que precisa da cidade.");
        }
        this.place = optional(place, 60, "O lugar");
        this.city = city;
    }

    /** Sem os dois, ela passa anúncios o tempo todo. O fim pode ser no dia seguinte: das 18h às 2h. */
    public void changeHours(final LocalTime opensAt, final LocalTime closesAt) {
        if ((opensAt == null) != (closesAt == null)) {
            throw new IllegalArgumentException("Preencha os dois horários, ou deixe os dois em branco.");
        }
        if (opensAt != null && opensAt.equals(closesAt)) {
            throw new IllegalArgumentException("Os dois horários são iguais. Para a TV não apagar, deixe os dois em branco.");
        }
        this.opensAt = opensAt;
        this.closesAt = closesAt;
    }

    public void mount(final ScreenMount mount) {
        this.mount = mount;
    }

    /** Passa anúncios em pé. No painel, quem manda é a forma dele. */
    public boolean isStanding() {
        return wall == null ? mount != ScreenMount.LYING : wall.getShape() == WallShape.STANDING;
    }

    public boolean isClosedAt(final LocalTime time) {
        if (opensAt == null) {
            return false;
        }
        boolean beforeOpening = time.isBefore(opensAt);
        boolean afterClosing = !time.isBefore(closesAt);
        return opensAt.isBefore(closesAt) ? beforeOpening || afterClosing : beforeOpening && afterClosing;
    }

    public void identifyUntil(final Instant until) {
        this.identifyUntil = until;
    }

    public void changeTransition(final Transition transition) {
        this.varyTransition = transition == null;
        this.transition = transition == null ? Transition.FADE : transition;
    }

    /** O link sem texto ganha um texto padrão, para a pessoa saber o que fazer com o código. */
    public void changeLayout(final ScreenLayout layout, final String columnText, final String columnLink) {
        this.layout = layout;
        this.columnLink = Links.normalize(columnLink);
        String text = optional(columnText, 40, "O texto da coluna");
        this.columnText = text == null && this.columnLink != null ? "Aponte a câmera" : text;
    }

    public void changeColumn(final boolean logo, final boolean forecast) {
        this.columnLogo = logo;
        this.columnForecast = forecast;
    }

    public void changeFooter(final ScreenFooter footer, final String ticker, final String storeHours,
                             final String storeContact) {
        this.ticker = optional(phrases(ticker), 400, "O texto das frases");
        this.storeHours = optional(storeHours, 40, "O horário");
        this.storeContact = optional(storeContact, 30, "O contato");
        if (footer == ScreenFooter.TICKER && this.ticker == null) {
            throw new IllegalArgumentException("Escreva pelo menos uma frase para o rodapé.");
        }
        if (footer == ScreenFooter.FORECAST && city == null) {
            throw new IllegalArgumentException("Escolha a cidade da loja para mostrar a previsão.");
        }
        if (footer == ScreenFooter.FREE && stripShows == null) {
            throw new IllegalArgumentException("Escolha o que passa na faixa.");
        }
        if (footer == ScreenFooter.FREE && getStripShows().contains("TEXT") && stripText == null) {
            throw new IllegalArgumentException("Escreva o texto da faixa.");
        }
        this.footer = footer;
    }

    /** O rodapé livre. Sem o texto entre as escolhas, a API não vale. */
    public void changeStrip(final List<String> shows, final String text, final String api, final int every, final boolean still) {
        if (shows != null && !AdArt.BAND_SHOWS.containsAll(shows)) {
            throw new IllegalArgumentException("Escolha da lista o que passa na faixa.");
        }
        this.stripShows = shows == null || shows.isEmpty() ? null
                : STRIP_ORDER.stream().filter(shows::contains).collect(Collectors.joining(","));
        this.stripText = optional(phrases(text), 400, "O texto da faixa");
        AdArt.Api source = api == null || api.isBlank() || !getStripShows().contains("TEXT") ? null : new AdArt.Api(api, every).checked();
        this.stripApi = source == null ? null : source.address();
        this.stripEvery = source == null ? null : source.every();
        this.stripStill = still;
    }

    public List<String> getStripShows() {
        return stripShows == null ? List.of() : List.of(stripShows.split(","));
    }

    public String getStripText() {
        return stripText;
    }

    /** Nulo quando o texto não usa nenhuma. */
    public AdArt.Api getStripApi() {
        return stripApi == null ? null : new AdArt.Api(stripApi, stripEvery);
    }

    public boolean isStripStill() {
        return stripStill;
    }

    private static String phrases(final String text) {
        return text == null ? null : text.lines().map(String::strip).filter(l -> !l.isEmpty()).collect(Collectors.joining("\n"));
    }

    private static String optional(final String text, final int max, final String field) {
        if (text == null || text.isBlank()) {
            return null;
        }
        if (text.strip().length() > max) {
            throw new IllegalArgumentException(field + " pode ter no máximo " + max + " caracteres.");
        }
        return text.strip();
    }

    public ScreenLayout getLayout() {
        return layout;
    }

    public String getColumnText() {
        return columnText;
    }

    public String getColumnLink() {
        return columnLink;
    }

    public boolean isColumnLogo() {
        return columnLogo;
    }

    public boolean isColumnForecast() {
        return columnForecast;
    }

    public String getTicker() {
        return ticker;
    }

    public String getStoreHours() {
        return storeHours;
    }

    public String getStoreContact() {
        return storeContact;
    }

    public ScreenFooter getFooter() {
        return footer;
    }

    public String getPlace() {
        return place;
    }

    public Integer getNumber() {
        return number;
    }

    public LocalTime getOpensAt() {
        return opensAt;
    }

    public LocalTime getClosesAt() {
        return closesAt;
    }

    public ScreenMount getMount() {
        return mount;
    }

    public Instant getIdentifyUntil() {
        return identifyUntil;
    }

    public void changeAddress(final String address) {
        this.address = optional(address, 160, "O endereço");
    }

    public String getAddress() {
        return address;
    }

    /** De onde sai o trânsito. Nulo sem o endereço. */
    public String getDeparture() {
        return address == null || city == null ? address : address + ", " + city;
    }

    public String getCity() {
        return city;
    }

    /** Nula quando a TV varia. */
    public Transition getTransition() {
        return varyTransition ? null : transition;
    }

    public boolean isAcceptsThirdParty() {
        return acceptsThirdParty;
    }

    public boolean isOpenToThirdParty() {
        return acceptsThirdParty && organization != null && status == ScreenStatus.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public Organization getOrganization() {
        return organization;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public ScreenStatus getStatus() {
        return status;
    }
}
