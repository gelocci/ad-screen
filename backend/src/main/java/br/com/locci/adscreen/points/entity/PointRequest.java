package br.com.locci.adscreen.points.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "point_request")
public class PointRequest extends BaseAuditableEntity {

    public static final int MAX_QUANTITY = 100;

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

    protected PointRequest() {
    }

    public static PointRequest create(Organization organization, int quantity, Long quotedCents) {
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("Peça de 1 a " + MAX_QUANTITY + " pontos por vez.");
        }
        PointRequest request = new PointRequest();
        request.id = UUID.randomUUID();
        request.organization = organization;
        request.quantity = quantity;
        request.quotedCents = quotedCents;
        request.status = Status.PENDING;
        return request;
    }

    public void decide(Status decision) {
        if (status != Status.PENDING) {
            throw new IllegalArgumentException("Este pedido já foi respondido ou cancelado.");
        }
        status = decision;
    }

    public UUID getId() { return id; }
    public Organization getOrganization() { return organization; }
    public int getQuantity() { return quantity; }
    public Long getQuotedCents() { return quotedCents; }
    public Status getStatus() { return status; }
}
