package br.com.locci.adscreen.contact.entity;

import br.com.locci.adscreen.common.PhotoType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** Foto ou logo que veio com um pedido de anúncio. */
@Entity
@Table(name = "contact_photo")
public class ContactPhoto {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "message_id", nullable = false, updatable = false)
    private UUID messageId;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "content_type", nullable = false, length = 20)
    private String contentType;

    @Column(name = "data", nullable = false)
    private byte[] data;

    protected ContactPhoto() {
    }

    public ContactPhoto(UUID messageId, int position, byte[] data) {
        this.id = UUID.randomUUID();
        this.messageId = messageId;
        this.position = position;
        this.contentType = PhotoType.detect(data);
        this.data = data;
    }

    public String getContentType() { return contentType; }
    public byte[] getData() { return data; }
}
