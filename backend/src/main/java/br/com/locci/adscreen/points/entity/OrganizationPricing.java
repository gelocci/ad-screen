package br.com.locci.adscreen.points.entity;

import jakarta.persistence.*;

import java.util.UUID;

/** O que foi combinado só com um estabelecimento. O que fica nulo segue o preço padrão. */
@Entity
@Table(name = "organization_pricing")
public class OrganizationPricing {

    @Id
    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "monthly_cents")
    private Integer monthlyCents;

    @Column(name = "discount_every")
    private Integer discountEvery;

    @Column(name = "discount_percent")
    private Integer discountPercent;

    protected OrganizationPricing() {
    }

    public OrganizationPricing(UUID organizationId) {
        this.organizationId = organizationId;
    }

    public void change(Integer monthlyCents, Integer discountEvery, Integer discountPercent) {
        this.monthlyCents = monthlyCents;
        this.discountEvery = discountEvery;
        this.discountPercent = discountPercent;
    }

    public UUID getOrganizationId() { return organizationId; }
    public Integer getMonthlyCents() { return monthlyCents; }
    public Integer getDiscountEvery() { return discountEvery; }
    public Integer getDiscountPercent() { return discountPercent; }
}
