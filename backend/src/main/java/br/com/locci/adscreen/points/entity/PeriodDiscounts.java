package br.com.locci.adscreen.points.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** O desconto, em %, para cada tempo que dá para contratar. No preço próprio, o que fica nulo segue o padrão. */
@Embeddable
public record PeriodDiscounts(
        @Column(name = "discount_1_month") Integer month1,
        @Column(name = "discount_3_months") Integer months3,
        @Column(name = "discount_6_months") Integer months6,
        @Column(name = "discount_12_months") Integer months12) {

    public static final List<Integer> PERIODS = List.of(1, 3, 6, 12);
    public static final PeriodDiscounts UNSET = new PeriodDiscounts(null, null, null, null);

    public static String label(int months) {
        return months == 1 ? "1 mês" : months + " meses";
    }

    public Integer percent(int months) {
        return switch (months) {
            case 1 -> month1;
            case 3 -> months3;
            case 6 -> months6;
            case 12 -> months12;
            default -> throw new IllegalArgumentException("Escolha por quanto tempo.");
        };
    }

    PeriodDiscounts orElse(PeriodDiscounts standard) {
        return new PeriodDiscounts(month1 == null ? standard.month1 : month1, months3 == null ? standard.months3 : months3,
                months6 == null ? standard.months6 : months6, months12 == null ? standard.months12 : months12);
    }

    void requireComplete() {
        if (values().anyMatch(p -> p == null || p < 0 || p > 100)) {
            throw new IllegalArgumentException("O desconto por tempo vai de 0 a 100%.");
        }
    }

    public boolean isUnset() {
        return values().allMatch(Objects::isNull);
    }

    private Stream<Integer> values() {
        return Stream.of(month1, months3, months6, months12);
    }
}
