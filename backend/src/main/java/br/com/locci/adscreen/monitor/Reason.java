package br.com.locci.adscreen.monitor;

/** Por que uma TV ficou sem dar sinal, pelo que ela conta quando volta. */
public enum Reason {
    INTERNET("A internet da loja caiu", "A TV continuou ligada, passando os anúncios."),
    SERVER("O AdScreen não respondeu", "A TV continuou ligada, passando os anúncios."),
    STANDBY("Provável: TV em espera", "Ela voltou de onde tinha parado."),
    CLOSED("A página foi fechada", "Ela voltou abrindo a página do zero."),
    POWER("Provável: TV desligada", "Ela voltou abrindo a página do zero."),
    REPLACED("O aparelho foi trocado", null),
    UNKNOWN("Motivo desconhecido", null);

    private final String label;
    private final String detail;

    Reason(String label, String detail) {
        this.label = label;
        this.detail = detail;
    }

    public String getLabel() { return label; }
    public String getDetail() { return detail; }
}
