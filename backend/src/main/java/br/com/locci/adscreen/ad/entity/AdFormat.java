package br.com.locci.adscreen.ad.entity;

/** O desenho do anúncio. ad.js sabe montar cada um. */
public enum AdFormat {
    TEXT("Título e foto", 0),
    PRICE("Preço gigante", 0),
    TABLE("Tabela de preços", 6),
    SHOWCASE("Vitrine de produtos", 3),
    /** A lista de preços, com o destaque passando por um produto de cada vez. O título só identifica o anúncio no painel. */
    MENU("Cardápio", 6),
    /** A foto ocupa a tela, com uma faixa de texto embaixo. */
    PHOTO("Foto com legenda", 0),
    /** Com contagem regressiva. Sai do ar sozinha quando acaba. */
    FLASH("Oferta relâmpago", 0),
    QR("QR code", 0),
    NOTICE("Aviso da loja", 0),
    /** Hora, dia e tempo da cidade da TV. O título só identifica o anúncio no painel. */
    CLOCK("Hora e tempo", 0),
    /** Uma notícia por vez, do Digest. O título só identifica o anúncio no painel. */
    NEWS("Notícias do dia", 0),
    /** Quem faz aniversário na semana e, no dia, os parabéns. O título só identifica o anúncio no painel. */
    BIRTHDAYS("Aniversariantes", 0),
    /** A foto, uma palavra grande e um selo, com efeitos de AdMotion. */
    MOTION("Anúncio animado", 0),
    /** A imagem ou o vídeo do cliente ocupa a tela toda, e o título só identifica o anúncio no painel. */
    IMAGE("Minha imagem ou vídeo", 0),
    /** A pessoa arruma textos, fotos e cores como quiser. O título só identifica o anúncio no painel. */
    FREE("Formato livre", 0),
    /** Daqui em diante, os anúncios premium: cenas prontas, só para a organização que contratou. O céu muda com o tempo da cidade da TV. */
    SKY("Tempo vivo", 0),
    STAGE("Produto no palco", 0),
    FIREWORKS("Contagem com fogos", 0),
    FLAPS("Painel de aeroporto", 4),
    /** O título só identifica o anúncio no painel. */
    CAROUSEL("Vitrine que gira", 4),
    NEON("Letreiro neon", 0);

    private final String label;
    private final int maxItems;

    AdFormat(String label, int maxItems) {
        this.label = label;
        this.maxItems = maxItems;
    }

    public String getLabel() { return label; }
    public int getMaxItems() { return maxItems; }

    public boolean isPremium() { return compareTo(SKY) >= 0; }

    /** Mostra dados da empresa, que mudam sem nova aprovação: só passa nas TVs dela. */
    public boolean isInternal() { return this == BIRTHDAYS; }
}
