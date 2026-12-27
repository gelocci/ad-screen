package br.com.locci.adscreen.points.controller;

import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.service.Money;

import java.util.List;

/** Quanto custa um período para uma TV e para um grupo que já ganha desconto. */
public record PriceExample(String period, String one, String group) {

    /** Vazio quando o preço é a combinar. */
    public static List<PriceExample> of(PointPricing pricing) {
        if (pricing.getMonthlyCents() == null) {
            return List.of();
        }
        return PeriodDiscounts.PERIODS.stream().map(months -> new PriceExample(PeriodDiscounts.label(months),
                Money.format(pricing.priceFor(1, months).total()),
                Money.format(pricing.priceFor(pricing.getDiscountEvery(), months).total()))).toList();
    }
}
