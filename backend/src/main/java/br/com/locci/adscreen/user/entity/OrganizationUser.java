package br.com.locci.adscreen.user.entity;

import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.Set;

@Entity
@Table(name = "organization_user")
public class OrganizationUser {

    @EmbeddedId
    private OrganizationUserId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("organizationId")
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("userId")
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private OrganizationUserRole role;

    /** Vale para quem não é administrador. */
    @Convert(converter = PermissionsConverter.class)
    @Column(name = "permissions", nullable = false, length = 100)
    private Set<Permission> permissions;

    @Column(name = "monthly_limit_cents")
    private Integer monthlyLimitCents;

    /** Recebe o e-mail quando uma TV sai do ar. */
    @Column(name = "gets_alerts", nullable = false)
    private boolean getsAlerts;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    protected OrganizationUser() {
    }

    public static OrganizationUser link(Organization organization, AppUser user, OrganizationUserRole role) {
        OrganizationUser link = new OrganizationUser();
        link.id = new OrganizationUserId(organization.getId(), user.getId());
        link.organization = organization;
        link.user = user;
        link.role = role;
        link.permissions = role == OrganizationUserRole.EDITOR ? Set.of(Permission.ADS) : Set.of();
        link.joinedAt = Instant.now();
        return link;
    }

    public static OrganizationUser join(Organization organization, AppUser user, Access access) {
        OrganizationUser link = link(organization, user, OrganizationUserRole.VIEWER);
        link.grant(access);
        return link;
    }

    public void grant(Access access) {
        if (!access.administrator()) {
            role = access.can(Permission.ADS) ? OrganizationUserRole.EDITOR : OrganizationUserRole.VIEWER;
        } else if (!isAdministrator()) {
            role = OrganizationUserRole.ADMIN;
        }
        permissions = access.permissions();
        monthlyLimitCents = access.monthlyLimitCents();
    }

    public void changeAlerts(final boolean getsAlerts) {
        this.getsAlerts = getsAlerts;
    }

    public boolean isGettingAlerts() {
        return getsAlerts;
    }

    public boolean isAdministrator() {
        return role == OrganizationUserRole.OWNER || role == OrganizationUserRole.ADMIN;
    }

    public Access access() {
        return new Access(isAdministrator(), permissions, monthlyLimitCents);
    }

    public OrganizationUserId getId() { return id; }
    public Organization getOrganization() { return organization; }
    public AppUser getUser() { return user; }
    public OrganizationUserRole getRole() { return role; }
    public Instant getJoinedAt() { return joinedAt; }
}
