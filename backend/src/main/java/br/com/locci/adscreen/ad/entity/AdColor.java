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

    public String getLabel() { return label; }
    public String getBackground() { return background; }
    public String getInk() { return ink; }
}
