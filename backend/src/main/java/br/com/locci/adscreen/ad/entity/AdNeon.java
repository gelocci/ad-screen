package br.com.locci.adscreen.ad.entity;

/** O desenho ao lado das palavras do letreiro neon. premium.js desenha cada um. */
public enum AdNeon {
    BEER("Chope"), COFFEE("Café"), PIZZA("Pizza"), HEART("Coração"), SCISSORS("Tesoura"), DUMBBELL("Halter"), NONE("Nenhum");

    private final String label;

    AdNeon(String label) { this.label = label; }

    public String getLabel() { return label; }
}
