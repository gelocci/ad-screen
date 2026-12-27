package br.com.locci.adscreen.ad.entity;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "ad_image")
public class AdImage {

    @Id
    @Column(name = "ad_id", nullable = false, updatable = false)
    private UUID adId;

    @Column(name = "content_type", nullable = false, length = 20)
    private String contentType;

    @Column(name = "data", nullable = false)
    private byte[] data;

    protected AdImage() {
    }

    public AdImage(UUID adId, String contentType, byte[] data) {
        this.adId = adId;
        this.contentType = contentType;
        this.data = data;
    }

    public String getContentType() { return contentType; }
    public byte[] getData() { return data; }
}
