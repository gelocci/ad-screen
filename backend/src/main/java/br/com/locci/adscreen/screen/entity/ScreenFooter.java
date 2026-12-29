package br.com.locci.adscreen.screen.entity;

/** O que fica fixo embaixo dos anúncios. */
public enum ScreenFooter {
    NONE("Sem rodapé"),
    FREE("Faixa livre, você escolhe o que passa"),
    INFO("Hora, dia e temperatura"),
    TICKER("Frases correndo"),
    NEWS("Notícias do dia"),
    STORE("Dados da loja"),
    FORECAST("Previsão dos próximos dias"),
    /** Só aparece quando há outro anúncio para mostrar. */
    NEXT("A seguir, com o próximo anúncio");

    private final String label;

    ScreenFooter(String label) {
        this.label = label;
    }

    public String getLabel() { return label; }
}
