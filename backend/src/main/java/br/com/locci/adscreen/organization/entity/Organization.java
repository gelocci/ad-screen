package br.com.locci.adscreen.organization.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "organization")
public class Organization extends BaseAuditableEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "slug", nullable = false, unique = true, length = 100)
    private String slug;

    @Column(name = "active", nullable = false)
    private Boolean active;

    /** Quantas TVs o dono do AdScreen habilitou para este estabelecimento. */
    @Column(name = "screen_limit", nullable = false)
    private int screenLimit;

    /** Nulo quando não há logo. Muda a cada troca, para as TVs buscarem o novo. */
    @Column(name = "logo_version")
    private UUID logoVersion;

    protected Organization() {
    }

    public static Organization create(final String name, final String slug) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Organization name is required.");
        }
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("Organization slug is required.");
        }

        Organization organization = new Organization();
        organization.id = UUID.randomUUID();
        organization.name = name;
        organization.slug = slug;
        organization.active = Boolean.TRUE;
        return organization;
    }

    public void rename(final String name) {
        if (name == null || name.isBlank() || name.strip().length() > 100) {
            throw new IllegalArgumentException("Dê um nome de até 100 caracteres.");
        }
        this.name = name.strip();
    }

    public void changeScreenLimit(final int screenLimit) {
        requireValidLimit(screenLimit);
        this.screenLimit = screenLimit;
    }

    public static void requireValidLimit(final int screenLimit) {
        if (screenLimit < 0 || screenLimit > 500) {
            throw new IllegalArgumentException("A quantidade de TVs vai de 0 a 500.");
        }
    }

    public void changeLogo() {
        this.logoVersion = UUID.randomUUID();
    }

    public UUID getLogoVersion() {
        return logoVersion;
    }

    public int getScreenLimit() {
        return screenLimit;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public Boolean getActive() {
        return active;
    }
}
