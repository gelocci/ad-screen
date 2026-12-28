package br.com.locci.adscreen.screen.entity;

/** Como as TVs ficam na parede. As posições vão da esquerda para a direita e de cima para baixo. */
public enum WallShape {
    SIX("6 TVs, um anúncio só", 3, 2),
    FOUR("4 TVs, um anúncio só", 2, 2),
    ROW("3 TVs em fila, um produto em cada", 3, 1),
    STANDING("3 TVs em pé, um produto em cada", 3, 1),
    /** As duas da direita mostram hora com o tempo e o QR code ou recado. */
    MIXED("4 TVs com um anúncio e 2 com informações", 3, 2);

    /** Quantas TVs livres o menor painel pede. */
    public static final int SMALLEST = 3;

    private final String label;
    private final int columns;
    private final int rows;

    WallShape(String label, int columns, int rows) {
        this.label = label;
        this.columns = columns;
        this.rows = rows;
    }

    public String getLabel() { return label; }
    public int getColumns() { return columns; }
    public int getRows() { return rows; }
    public int getSize() { return columns * rows; }
}
