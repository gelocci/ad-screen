package br.com.locci.adscreen.organization.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** Fora de Organization para o arquivo só ser lido quando a TV pede. */
@Entity
@Table(name = "organization_logo")
public class OrganizationLogo {

    @Id
    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "content_type", nullable = false, length = 20)
    private String contentType;

    @Column(name = "data", nullable = false)
    private byte[] data;

    protected OrganizationLogo() {
    }

    public OrganizationLogo(UUID organizationId, String contentType, byte[] data) {
        this.organizationId = organizationId;
        this.contentType = contentType;
        this.data = data;
    }

    public String getContentType() { return contentType; }
    public byte[] getData() { return data; }
}
