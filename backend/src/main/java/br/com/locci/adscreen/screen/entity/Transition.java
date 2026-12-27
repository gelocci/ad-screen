package br.com.locci.adscreen.screen.entity;

/** Como um anúncio dá lugar ao outro. Onde ela é nula, a TV varia a cada anúncio. As animações estão em ad.css, na classe ad-enter-*. */
public enum Transition {
    FADE("Suave"),
    SLIDE("Deslizar"),
    ZOOM("Aproximar"),
    CURTAIN("Cortina"),
    ARCHES("Arco"),
    NONE("Direto, sem efeito");

    private final String label;

    Transition(String label) {
        this.label = label;
    }

    public String getLabel() { return label; }
    public String getCssClass() { return "ad-enter-" + name().toLowerCase(); }
}
