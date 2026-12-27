package br.com.locci.adscreen.screen.entity;

/** O que fica fixo embaixo dos anúncios. */
public enum ScreenFooter {
    NONE("Sem rodapé"),
    INFO("Hora, dia e temperatura");

    private final String label;

    ScreenFooter(String label) {
        this.label = label;
    }

    public String getLabel() { return label; }
}
