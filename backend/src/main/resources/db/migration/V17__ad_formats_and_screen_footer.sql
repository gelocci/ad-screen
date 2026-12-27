-- Formato do anúncio. Toma o lugar de full_screen, que fica na tabela sem uso.
ALTER TABLE ad ADD COLUMN format VARCHAR(20) NOT NULL DEFAULT 'TEXT';
ALTER TABLE ad ADD CONSTRAINT chk_ad_format CHECK (format IN ('TEXT', 'IMAGE', 'PRICE', 'TABLE', 'SHOWCASE'));
UPDATE ad SET format = 'IMAGE' WHERE full_screen;
ALTER TABLE ad ADD COLUMN price_cents INTEGER CHECK (price_cents BETWEEN 1 AND 99999999);
-- Sobe a cada alteração, inclusive quando só um produto muda.
ALTER TABLE ad ADD COLUMN revision INTEGER NOT NULL DEFAULT 0;

-- Produtos da tabela de preços e da vitrine.
CREATE TABLE ad_item (
    id            UUID PRIMARY KEY,
    ad_id         UUID NOT NULL REFERENCES ad(id) ON DELETE CASCADE,
    position      INTEGER NOT NULL,
    name          VARCHAR(28) NOT NULL,
    price_cents   INTEGER NOT NULL CHECK (price_cents BETWEEN 1 AND 99999999),
    detail        VARCHAR(12),
    code          VARCHAR(6),
    image_version UUID
);
CREATE INDEX idx_ad_item_ad_id ON ad_item(ad_id, position);

CREATE TABLE ad_item_image (
    item_id      UUID PRIMARY KEY REFERENCES ad_item(id) ON DELETE CASCADE,
    content_type VARCHAR(20) NOT NULL,
    data         BYTEA NOT NULL
);

-- Rodapé da TV. A cidade dá a temperatura e o fuso.
ALTER TABLE screen ADD COLUMN footer VARCHAR(20) NOT NULL DEFAULT 'NONE' CHECK (footer IN ('NONE', 'INFO'));
ALTER TABLE screen ADD COLUMN city VARCHAR(80);
