package br.com.locci.adscreen.ad.entity;

public enum PlacementStatus {
    PENDING("Aguardando o local", "badge-pending"),
    APPROVED("Aprovado", "badge-active"),
    REJECTED("Recusado", "badge-inactive");

    private final String label;
    private final String cssClass;

    PlacementStatus(String label, String cssClass) {
        this.label = label;
        this.cssClass = cssClass;
    }

    public String getLabel() { return label; }
    public String getCssClass() { return cssClass; }
}
