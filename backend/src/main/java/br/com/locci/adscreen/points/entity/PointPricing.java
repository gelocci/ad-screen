package br.com.locci.adscreen.points.entity;

import jakarta.persistence.*;

/** Preço padrão, em linha única. Um ponto é uma TV. */
@Entity
@Table(name = "point_pricing")
public class PointPricing {

    public static final int ID = 1;

    @Id
    @Column(name = "id")
    private Integer id;

    @Column(name = "monthly_cents")
    private Integer monthlyCents;

    @Column(name = "discount_every", nullable = false)
    private int discountEvery;

    @Column(name = "discount_percent", nullable = false)
    private int discountPercent;

    protected PointPricing() {
    }

    public void change(Integer monthlyCents, int discountEvery, int discountPercent) {
        if (monthlyCents != null && (monthlyCents < 1 || monthlyCents > 10_000_000)) {
            throw new IllegalArgumentException("Confira o preço por ponto.");
        }
        if (discountEvery < 2 || discountEvery > 100) {
            throw new IllegalArgumentException("O desconto pode valer a cada 2 a 100 pontos.");
        }
        if (discountPercent < 0 || discountPercent > 100) {
            throw new IllegalArgumentException("O desconto vai de 0 a 100%.");
        }
        this.monthlyCents = monthlyCents;
        this.discountEvery = discountEvery;
        this.discountPercent = discountPercent;
    }

    /** O preço que vale para um estabelecimento: o combinado com ele e, no que faltar, o padrão. Não vai para o banco. */
    public PointPricing with(OrganizationPricing own) {
        PointPricing result = new PointPricing();
        result.change(own.getMonthlyCents() == null ? monthlyCents : own.getMonthlyCents(),
                own.getDiscountEvery() == null ? discountEvery : own.getDiscountEvery(),
                own.getDiscountPercent() == null ? discountPercent : own.getDiscountPercent());
        return result;
    }

    /**
     * Mensalidade em centavos, ou null sem preço definido. O desconto vale para cada grupo completo:
     * a cada 3, com 7 pontos, 6 têm desconto e 1 sai pelo preço cheio. A mesma conta está em points.js.
     */
    public Long monthlyFor(int points) {
        if (monthlyCents == null) {
            return null;
        }
        long discounted = points - points % discountEvery;
        long discount = Math.round(discounted * monthlyCents * discountPercent / 100.0);
        return (long) points * monthlyCents - discount;
    }

    public Integer getMonthlyCents() { return monthlyCents; }
    public int getDiscountEvery() { return discountEvery; }
    public int getDiscountPercent() { return discountPercent; }
}
