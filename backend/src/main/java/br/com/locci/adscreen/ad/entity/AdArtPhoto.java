package br.com.locci.adscreen.ad.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** Uma foto do formato livre. Trocar a foto cria outra, então o id serve de versão. */
@Entity
@Table(name = "ad_art_photo")
public class AdArtPhoto {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "ad_id", nullable = false, updatable = false)
    private UUID adId;

    @Column(name = "content_type", nullable = false, length = 20)
    private String contentType;

    @Column(name = "data", nullable = false)
    private byte[] data;

    protected AdArtPhoto() {
    }

    public AdArtPhoto(UUID adId, String contentType, byte[] data) {
        this.id = UUID.randomUUID();
        this.adId = adId;
        this.contentType = contentType;
        this.data = data;
    }

    public UUID getId() { return id; }
    public String getContentType() { return contentType; }
    public byte[] getData() { return data; }
}
