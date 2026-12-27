package br.com.locci.adscreen.team;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.user.entity.Access;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.user.entity.PermissionsConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Convite esperando a pessoa aceitar. Do link só fica guardado o hash: mandar de novo gera outro link. */
@Entity
@Table(name = "organization_invite")
public class OrganizationInvite extends BaseAuditableEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "administrator", nullable = false)
    private boolean administrator;

    @Convert(converter = PermissionsConverter.class)
    @Column(name = "permissions", nullable = false, length = 100)
    private Set<Permission> permissions;

    @Column(name = "monthly_limit_cents")
    private Integer monthlyLimitCents;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected OrganizationInvite() {
    }

    static OrganizationInvite create(Organization organization, String name, String email, Access access) {
        OrganizationInvite invite = new OrganizationInvite();
        invite.id = UUID.randomUUID();
        invite.organization = organization;
        invite.name = name;
        invite.email = email;
        invite.administrator = access.administrator();
        invite.permissions = access.permissions();
        invite.monthlyLimitCents = access.monthlyLimitCents();
        return invite;
    }

    void send(String tokenHash, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    public boolean isExpired() {
        return !Instant.now().isBefore(expiresAt);
    }

    public Access access() {
        return new Access(administrator, permissions, monthlyLimitCents);
    }

    public UUID getId() { return id; }
    public Organization getOrganization() { return organization; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public Instant getExpiresAt() { return expiresAt; }
}
