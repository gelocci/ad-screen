package br.com.locci.adscreen.screen.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "screen")
public class Screen extends BaseAuditableEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 50)
    private ScreenStatus status;

    /** A TV aparece para anunciantes de outras organizações, que dependem de aprovação. */
    @Column(name = "accepts_third_party", nullable = false)
    private boolean acceptsThirdParty;

    @Enumerated(EnumType.STRING)
    @Column(name = "transition", nullable = false, length = 20)
    private Transition transition;

    @Enumerated(EnumType.STRING)
    @Column(name = "footer", nullable = false, length = 20)
    private ScreenFooter footer;

    /** "Campinas, SP". Dá a temperatura e o fuso do rodapé. */
    @Column(name = "city", length = 80)
    private String city;

    protected Screen() {}

    public static Screen create(final String name, final String description) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Screen name is required.");
        }

        Screen screen = new Screen();
        screen.id = UUID.randomUUID();
        screen.name = name;
        screen.description = description;
        screen.status = ScreenStatus.PENDING;
        screen.transition = Transition.FADE;
        screen.footer = ScreenFooter.NONE;
        return screen;
    }

    public void assignOrganization(final Organization organization) {
        this.organization = organization;

        if (this.status == ScreenStatus.PENDING) {
            this.status = ScreenStatus.ACTIVE;
        }
    }

    /** Volta a ser uma TV sem dono: ela mostra o QR code de novo. */
    public void release() {
        this.organization = null;
        this.status = ScreenStatus.PENDING;
        this.acceptsThirdParty = false;
        this.transition = Transition.FADE;
        this.footer = ScreenFooter.NONE;
        this.city = null;
    }

    public void rename(final String name) {
        if (name == null || name.isBlank() || name.strip().length() > 60) {
            throw new IllegalArgumentException("Dê um nome de até 60 caracteres para a TV.");
        }
        this.name = name.strip();
    }

    public void configure(final String name, final boolean acceptsThirdParty, final Transition transition) {
        rename(name);
        this.acceptsThirdParty = acceptsThirdParty;
        this.transition = transition;
    }

    public void changeFooter(final ScreenFooter footer, final String city) {
        this.footer = footer;
        this.city = city;
    }

    public ScreenFooter getFooter() {
        return footer;
    }

    public String getCity() {
        return city;
    }

    public Transition getTransition() {
        return transition;
    }

    public boolean isAcceptsThirdParty() {
        return acceptsThirdParty;
    }

    public boolean isOpenToThirdParty() {
        return acceptsThirdParty && organization != null && status == ScreenStatus.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public Organization getOrganization() {
        return organization;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public ScreenStatus getStatus() {
        return status;
    }
}
