package br.com.locci.adscreen.ad.entity;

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

    public String getLabel() { return label; }
    public String getBackground() { return background; }
    public String getInk() { return ink; }
}
