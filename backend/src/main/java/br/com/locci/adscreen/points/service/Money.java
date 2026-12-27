package br.com.locci.adscreen.points.service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/** Reais na tela, centavos no banco. */
public final class Money {

    private static final Locale BRAZIL = Locale.of("pt", "BR");

    private Money() {
    }

    public static String format(Number cents) {
        if (cents == null) {
            return "a combinar";
        }
        return NumberFormat.getCurrencyInstance(BRAZIL)
                .format(BigDecimal.valueOf(cents.longValue(), 2))
                .replace('\u00a0', ' ');
    }

    /** Como o preço volta para o campo do formulário: "49,90", ou vazio. */
    public static String toInput(Integer cents) {
        return cents == null ? "" : format(cents).replace("R$", "").strip();
    }

    /** Aceita "49,90", "49.90", "49" e "1.250,00". Em branco vira null. */
    public static Integer parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.replace("R$", "").strip();
        if (value.contains(",")) {
            value = value.replace(".", "").replace(',', '.');
        }
        try {
            return new BigDecimal(value).movePointRight(2).intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException("Escreva o preço como 49,90.");
        }
    }
}
