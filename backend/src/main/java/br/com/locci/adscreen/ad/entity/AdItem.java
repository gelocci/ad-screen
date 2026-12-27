package br.com.locci.adscreen.ad.entity;

import jakarta.persistence.*;

import java.util.UUID;

/** Um produto da tabela de preços ou da vitrine. */
@Entity
@Table(name = "ad_item")
public class AdItem {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "ad_id", nullable = false, updatable = false)
    private Ad ad;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "name", nullable = false, length = 28)
    private String name;

    @Column(name = "price_cents", nullable = false)
    private int priceCents;

    /** Unidade, como "kg". */
    @Column(name = "detail", length = 12)
    private String detail;

    /** O número que o cliente fala no balcão: "Peça o 27". */
    @Column(name = "code", length = 6)
    private String code;

    @Column(name = "image_version")
    private UUID imageVersion;

    protected AdItem() {
    }

    AdItem(Ad ad) {
        this.id = UUID.randomUUID();
        this.ad = ad;
    }

    void update(int position, String name, int priceCents, String detail, String code) {
        this.position = position;
        this.name = name;
        this.priceCents = priceCents;
        this.detail = detail;
        this.code = code;
    }

    public void changeImage() { imageVersion = UUID.randomUUID(); }
    public void removeImage() { imageVersion = null; }

    public int getPosition() { return position; }
    public UUID getId() { return id; }
    public String getName() { return name; }
    public int getPriceCents() { return priceCents; }
    public String getDetail() { return detail; }
    public String getCode() { return code; }
    public UUID getImageVersion() { return imageVersion; }
}
