package br.com.locci.adscreen.screen.entity;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.qr.Links;
import jakarta.persistence.*;

import java.util.UUID;

/** Várias TVs que passam juntas a programação de uma delas. */
@Entity
@Table(name = "wall")
public class Wall {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    private Organization organization;

    /** A TV dona da programação, da transição e da cidade. */
    @Column(name = "lead_screen_id", nullable = false, updatable = false)
    private UUID leadScreenId;

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "shape", nullable = false, updatable = false, length = 20)
    private WallShape shape;

    /** Falso enquanto as TVs mostram o número delas para a pessoa dizer a ordem. */
    @Column(name = "ready", nullable = false)
    private boolean ready;

    /** Moldura entre duas telas, em centésimos da largura de uma TV. O desenho continua por trás dela. */
    @Column(name = "gap", nullable = false)
    private int gap;

    /** Para as TVs em pé: para que lado elas foram viradas. */
    @Column(name = "turned_left", nullable = false)
    private boolean turnedLeft;

    /** O que passa na última TV do painel com informações. */
    @Column(name = "info_text", length = 60)
    private String infoText;

    @Column(name = "info_link", length = 300)
    private String infoLink;

    protected Wall() {
    }

    public static Wall create(Organization organization, UUID leadScreenId, String name, WallShape shape,
                              String infoText, String infoLink) {
        Wall wall = new Wall();
        wall.id = UUID.randomUUID();
        wall.organization = organization;
        wall.leadScreenId = leadScreenId;
        wall.shape = shape;
        wall.configure(name, 2, false, infoText, infoLink);
        return wall;
    }

    public void configure(String name, int gap, boolean turnedLeft, String infoText, String infoLink) {
        if (name == null || name.isBlank() || name.strip().length() > 60) {
            throw new IllegalArgumentException("Dê um nome de até 60 caracteres para o painel.");
        }
        if (gap < 0 || gap > 10) {
            throw new IllegalArgumentException("Escolha a moldura na lista.");
        }
        this.name = name.strip();
        this.gap = gap;
        this.turnedLeft = turnedLeft;
        if (shape == WallShape.MIXED) {
            String link = Links.normalize(infoLink);
            String text = infoText == null || infoText.isBlank() ? null : infoText.strip();
            if (text == null && link == null) {
                throw new IllegalArgumentException("Escreva um recado ou o endereço do QR code para a última TV.");
            }
            if (text != null && text.length() > 60) {
                throw new IllegalArgumentException("O recado pode ter no máximo 60 caracteres.");
            }
            this.infoText = text == null ? "Aponte a câmera" : text;
            this.infoLink = link;
        }
    }

    public void assembled() { ready = true; }
    public void reassemble() { ready = false; }

    public UUID getId() { return id; }
    public Organization getOrganization() { return organization; }
    public UUID getLeadScreenId() { return leadScreenId; }
    public String getName() { return name; }
    public WallShape getShape() { return shape; }
    public boolean isReady() { return ready; }
    public int getGap() { return gap; }
    public boolean isTurnedLeft() { return turnedLeft; }
    public String getInfoText() { return infoText; }
    public String getInfoLink() { return infoLink; }
}
