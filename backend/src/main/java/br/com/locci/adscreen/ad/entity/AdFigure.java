package br.com.locci.adscreen.ad.entity;

/** O desenho atrás do texto. Quem desenha é o ad.js, com estes mesmos nomes. */
public enum AdFigure {
    PLAIN("Liso"),
    ARCHES("Arcos"),
    RAYS("Raios"),
    DOTS("Bolinhas"),
    STRIPES("Listras"),
    WAVES("Ondas"),
    CIRCLES("Círculos"),
    CONFETTI("Confete");

    private final String label;

    AdFigure(String label) {
        this.label = label;
    }

    public String getLabel() { return label; }
}
