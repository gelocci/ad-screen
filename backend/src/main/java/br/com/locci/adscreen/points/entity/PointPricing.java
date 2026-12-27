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

    @Embedded
    private PeriodDiscounts periods;

    protected PointPricing() {
    }

    public void change(Integer monthlyCents, int discountEvery, int discountPercent, PeriodDiscounts periods) {
        if (monthlyCents != null && (monthlyCents < 1 || monthlyCents > 10_000_000)) {
            throw new IllegalArgumentException("Confira o preço por TV.");
        }
        if (discountEvery < 2 || discountEvery > 100) {
            throw new IllegalArgumentException("O desconto pode valer a cada 2 a 100 TVs.");
        }
        if (discountPercent < 0 || discountPercent > 100) {
            throw new IllegalArgumentException("O desconto vai de 0 a 100%.");
        }
        periods.requireComplete();
        this.monthlyCents = monthlyCents;
        this.discountEvery = discountEvery;
        this.discountPercent = discountPercent;
        this.periods = periods;
    }

    /** O preço que vale para um estabelecimento: o combinado com ele e, no que faltar, o padrão. Não vai para o banco. */
    public PointPricing with(OrganizationPricing own) {
        PointPricing result = new PointPricing();
        result.change(own.getMonthlyCents() == null ? monthlyCents : own.getMonthlyCents(),
                own.getDiscountEvery() == null ? discountEvery : own.getDiscountEvery(),
                own.getDiscountPercent() == null ? discountPercent : own.getDiscountPercent(), own.getPeriods().orElse(periods));
        return result;
    }

    /** Em centavos. Os dois descontos somam. */
    public record Price(long full, long byScreens, long byTime) {
        public long total() {
            return Math.max(0, full - byScreens - byTime);
        }
    }

    /**
     * O que se paga à vista, ou null sem preço definido. O desconto por número de TVs vale para cada grupo completo:
     * a cada 3, com 7 TVs, 6 têm desconto. O desconto por tempo vale para todas.
     */
    public Price priceFor(int screens, int months) {
        int periodPercent = periods.percent(months);
        if (monthlyCents == null) {
            return null;
        }
        long each = (long) monthlyCents * months;
        return new Price(screens * each,
                Math.round((screens - screens % discountEvery) * each * discountPercent / 100.0),
                Math.round(screens * each * periodPercent / 100.0));
    }

    public Integer getMonthlyCents() { return monthlyCents; }
    public int getDiscountEvery() { return discountEvery; }
    public int getDiscountPercent() { return discountPercent; }
    public PeriodDiscounts getPeriods() { return periods; }
}
