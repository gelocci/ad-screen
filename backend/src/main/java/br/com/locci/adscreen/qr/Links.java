package br.com.locci.adscreen.qr;

import java.net.URI;

/** O endereço que a pessoa digita para virar QR code. */
public final class Links {

    private static final int MAX = 300;

    private Links() {
    }

    /** "sualoja.com.br" vira "https://sualoja.com.br". Em branco vira null. */
    public static String normalize(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String link = text.strip();
        if (!link.contains("://")) {
            link = "https://" + link;
        }
        if (link.length() > MAX) {
            throw new IllegalArgumentException("O endereço pode ter no máximo " + MAX + " caracteres.");
        }
        try {
            URI uri = URI.create(link);
            String host = uri.getHost();
            if (host != null && host.contains(".") && uri.getScheme().toLowerCase().matches("https?")) {
                return link;
            }
        } catch (IllegalArgumentException e) {
            // cai no erro abaixo
        }
        throw new IllegalArgumentException("Esse endereço não parece um site. Escreva como www.sualoja.com.br.");
    }
}
