package br.com.locci.adscreen.user.entity;

/** O que o administrador da organização marca para cada pessoa. */
public enum Permission {
    ADS("Anúncios", "Criar, editar e escolher o que passa em cada TV."),
    SCREENS("TVs", "Ativar, editar e excluir TVs."),
    POINTS("Contratar pontos", "Contratar mais TVs em nome da organização."),
    USERS("Usuários", "Convidar pessoas e marcar o que elas podem fazer.");

    private final String label;
    private final String description;

    Permission(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String getLabel() { return label; }
    public String getDescription() { return description; }
}
