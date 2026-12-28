package br.com.locci.adscreen.points.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.persistence.*;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "point_request")
public class PointRequest extends BaseAuditableEntity {

    public static final int MAX_QUANTITY = 100;

    private static final Duration TIME_TO_PAY = Duration.ofMinutes(30);

    /** PENDING espera o pagamento até expiresAt. DECLINED é o cartão recusado. */
    public enum Status { PENDING, APPROVED, DECLINED }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "quoted_cents")
    private Long quotedCents;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status;

    /** Quem contratou. Nulo quando veio do cadastro da organização. */
    @Column(name = "requested_by")
    private UUID requestedBy;

    /** O total pago, à vista; nulo se o preço era "a combinar". */
    @Column(name = "added_cents")
    private Long addedCents;

    /** "Pix" ou "Visa final 4242". */
    @Column(name = "paid_with", length = 40)
    private String paidWith;

    /** Nulo nas contratações de antes dos períodos. */
    @Column(name = "months")
    private Integer months;

    /** Quantas dessas TVs já eram da organização. */
    @Column(name = "renewed", nullable = false)
    private int renewed;

    @ElementCollection
    @CollectionTable(name = "point_request_screen", joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "screen_id", nullable = false)
    private Set<UUID> screens = new HashSet<>();

    /** O copia e cola. Só no Pix. */
    @Column(name = "pix_code", length = 600)
    private String pixCode;

    /** Até quando dá para pagar. */
    @Column(name = "expires_at")
    private Instant expiresAt;

    /** Se estas TVs renovam sozinhas depois de pagas. Nulo não muda o que está. */
    @Column(name = "automatic")
    private Boolean automatic;

    protected PointRequest() {
    }

    /** Nasce esperando o pagamento. */
    public static PointRequest create(Organization organization, int quantity, Long quotedCents, Integer months) {
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("Contrate de 1 a " + MAX_QUANTITY + " TVs por vez.");
        }
        PointRequest request = new PointRequest();
        request.id = UUID.randomUUID();
        request.organization = organization;
        request.quantity = quantity;
        request.quotedCents = quotedCents;
        request.addedCents = quotedCents;
        request.months = months;
        request.status = Status.PENDING;
        request.expiresAt = Instant.now().plus(TIME_TO_PAY);
        return request;
    }

    public void requestedBy(UUID userId) {
        this.requestedBy = userId;
    }

    public void renewing(int renewed) {
        this.renewed = renewed;
    }

    public void forScreens(Collection<UUID> screens, Boolean automatic) {
        this.screens = new HashSet<>(screens);
        this.automatic = automatic;
    }

    public void payingWith(String paidWith) {
        this.paidWith = paidWith;
    }

    public void waitForPix(String pixCode) {
        this.paidWith = "Pix";
        this.pixCode = pixCode;
    }

    public void approve() {
        this.status = Status.APPROVED;
    }

    public void decline() {
        this.status = Status.DECLINED;
    }

    /** Outro pagamento tomou o lugar deste. */
    public void expire() {
        this.expiresAt = Instant.now();
    }

    public boolean isApproved() { return status == Status.APPROVED; }
    public boolean isDeclined() { return status == Status.DECLINED; }

    /** Ainda dá para pagar. */
    public boolean isWaiting() {
        return status == Status.PENDING && expiresAt.isAfter(Instant.now());
    }

    public UUID getId() { return id; }
    public Organization getOrganization() { return organization; }
    public int getQuantity() { return quantity; }
    public int getRenewed() { return renewed; }
    public Long getQuotedCents() { return quotedCents; }
    public String getPaidWith() { return paidWith; }
    public Integer getMonths() { return months; }
    public Long getAddedCents() { return addedCents; }
    public Status getStatus() { return status; }
    public Set<UUID> getScreens() { return screens; }
    public String getPixCode() { return pixCode; }
    public Instant getExpiresAt() { return expiresAt; }
    public Boolean getAutomatic() { return automatic; }
}
