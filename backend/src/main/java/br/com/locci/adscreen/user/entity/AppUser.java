package br.com.locci.adscreen.user.entity;

import java.time.Instant;
import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "app_user")
public class AppUser extends BaseAuditableEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "global_role", nullable = true, length = 20)
    private GlobalRole globalRole;

    @Column(name = "active", nullable = false)
    private Boolean active;

    @Column(name = "invite_hash", length = 64, unique = true)
    private String inviteHash;

    @Column(name = "invite_expires_at")
    private Instant inviteExpiresAt;

    @Column(name = "login_id", length = 255, unique = true)
    private String loginId;

    protected AppUser() {
    }

    public static AppUser create(final String name, final String email, final String passwordHash) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("User name is required.");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("User email is required.");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("User password is required.");
        }

        AppUser user = new AppUser();
        user.id = UUID.randomUUID();
        user.name = name;
        user.email = email;
        user.passwordHash = passwordHash;
        user.globalRole = null;
        user.active = Boolean.TRUE;
        return user;
    }

    /** Hash que nenhuma senha satisfaz: a conta existe, mas não entra até ganhar uma senha. */
    public static final String LOCKED_PASSWORD = "!";

    public boolean isLocked() {
        return LOCKED_PASSWORD.equals(passwordHash);
    }

    public void rename(final String name) {
        if (name == null || name.isBlank() || name.strip().length() > 100) {
            throw new IllegalArgumentException("Escreva o seu nome, com até 100 caracteres.");
        }
        this.name = name.strip();
    }

    public void changePassword(final String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    public void invite(final String inviteHash, final Instant expiresAt) {
        this.inviteHash = inviteHash;
        this.inviteExpiresAt = expiresAt;
    }

    public boolean isInviteValid(final Instant now) {
        return active && inviteExpiresAt != null && now.isBefore(inviteExpiresAt);
    }

    public void acceptInvite(final String newPasswordHash) {
        changePassword(newPasswordHash);
        invite(null, null);
    }

    /** Já entrou pelo Gelocci Auth ou já tem senha aqui. */
    public boolean hasAccess() {
        return loginId != null || !isLocked();
    }

    public void linkLogin(final String loginId) {
        this.loginId = loginId;
        invite(null, null);
    }

    public void changeEmail(final String email) {
        this.email = email;
    }

    public void makeSuperAdmin() {
        this.globalRole = GlobalRole.SUPERADMIN;
    }

    public boolean isSuperAdmin() {
        return globalRole == GlobalRole.SUPERADMIN;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getLoginId() { return loginId; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public GlobalRole getGlobalRole() { return globalRole; }
    public Boolean getActive() { return active; }
}
