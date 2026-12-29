package br.com.locci.adscreen.audit;

/** Os filtros do menu Auditoria. */
public enum AuditKind {
    AD("Anúncios"), SCREEN("TVs"), USER("Usuários"), MONEY("Preços e pagamentos"), LOGIN("Entradas"),
    /** Aparece só em "Tudo". */
    OTHER(null);

    private final String label;

    AuditKind(String label) { this.label = label; }

    public String getLabel() { return label; }
}
