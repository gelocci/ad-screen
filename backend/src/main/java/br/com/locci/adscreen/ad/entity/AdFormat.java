package br.com.locci.adscreen.ad.entity;

/** O desenho do anúncio. ad.js sabe montar cada um. */
public enum AdFormat {
    TEXT("Título e foto", 0),
    PRICE("Preço gigante", 0),
    TABLE("Tabela de preços", 6),
    SHOWCASE("Vitrine de produtos", 3),
    /** A imagem do cliente ocupa a tela toda, e o título só identifica o anúncio no painel. */
    IMAGE("Minha imagem", 0);

    private final String label;
    private final int maxItems;

    AdFormat(String label, int maxItems) {
        this.label = label;
        this.maxItems = maxItems;
    }

    public String getLabel() { return label; }
    public int getMaxItems() { return maxItems; }
}
