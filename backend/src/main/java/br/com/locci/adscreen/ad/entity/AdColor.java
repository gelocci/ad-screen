package br.com.locci.adscreen.ad.entity;

import java.util.List;

public enum AdColor {
    YELLOW("Amarelo", "#ffd21a", "#12123a"),
    RED("Vermelho", "#d8141c", "#ffffff"),
    ORANGE("Laranja", "#ff8a00", "#12123a"),
    BLUE("Azul", "#0a4fe0", "#ffffff"),
    GREEN("Verde", "#0b7a3c", "#ffffff"),
    PURPLE("Roxo", "#6a1fe0", "#ffffff");

    private final String label;
    private final String background;
    private final String ink;

    AdColor(String label, String background, String ink) {
        this.label = label;
        this.background = background;
        this.ink = ink;
    }

    /** Vizinhas que contrastam, para cada produto da vitrine ter a sua. A primeira é a cor do anúncio. */
    private static final List<AdColor> SHOWCASE = List.of(BLUE, YELLOW, GREEN, ORANGE, PURPLE, RED);

    public AdColor inShowcase(int position) {
        return SHOWCASE.get((SHOWCASE.indexOf(this) + position) % SHOWCASE.size());
    }

    /** A cor de texto que dá para ler sobre um fundo #rrggbb. A mesma conta está em Ad.ink, no ad.js. */
    public static String inkOn(String background) {
        int rgb = Integer.parseInt(background.substring(1), 16);
        double light = 0.2126 * linear(rgb >> 16) + 0.7152 * linear(rgb >> 8 & 255) + 0.0722 * linear(rgb & 255);
        return light > 0.198 ? "#12123a" : "#ffffff";
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    public String getLabel() { return label; }
    public String getBackground() { return background; }
    public String getInk() { return ink; }
}
