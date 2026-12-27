package br.com.locci.adscreen.points.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "point_request")
public class PointRequest extends BaseAuditableEntity {

    public static final int MAX_QUANTITY = 100;

    /** Hoje tudo entra como APPROVED. PENDING fica para quando houver pagamento a confirmar. */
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

    /** Nulo quando o preço era "a combinar" e nas contratações de antes dos períodos. */
    @Column(name = "months")
    private Integer months;

    /** Quantas dessas TVs já eram da organização. */
    @Column(name = "renewed", nullable = false)
    private int renewed;

    protected PointRequest() {
    }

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
        request.status = Status.APPROVED;
        return request;
    }

    public void requestedBy(UUID userId) {
        this.requestedBy = userId;
    }

    public void renewing(int renewed) {
        this.renewed = renewed;
    }

    public void paid(String paidWith) {
        this.paidWith = paidWith;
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
}
