package br.com.locci.adscreen.screen.entity;

/** Como a tela se divide, fora o rodapé. */
public enum ScreenLayout {
    SINGLE("Um anúncio na tela toda"),
    COLUMN("Anúncio e uma coluna com hora, tempo e QR code"),
    DOUBLE("Dois anúncios lado a lado");

    private final String label;

    ScreenLayout(String label) {
        this.label = label;
    }

    public String getLabel() { return label; }
}
