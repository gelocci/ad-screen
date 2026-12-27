-- Foto com legenda, oferta relâmpago, QR code, aviso e hora com o tempo.
ALTER TABLE ad DROP CONSTRAINT chk_ad_format;
ALTER TABLE ad ADD CONSTRAINT chk_ad_format CHECK (format IN
    ('TEXT', 'IMAGE', 'PRICE', 'TABLE', 'SHOWCASE', 'PHOTO', 'FLASH', 'QR', 'NOTICE', 'CLOCK'));
ALTER TABLE ad ADD COLUMN old_price_cents INTEGER CHECK (old_price_cents BETWEEN 1 AND 99999999);
-- Hora do relógio da loja, sem fuso.
ALTER TABLE ad ADD COLUMN ends_at TIMESTAMP WITHOUT TIME ZONE;
ALTER TABLE ad ADD COLUMN link VARCHAR(300);
ALTER TABLE ad ADD COLUMN event_date DATE;

-- Como a tela se divide, e os outros rodapés.
ALTER TABLE screen ADD COLUMN layout VARCHAR(20) NOT NULL DEFAULT 'SINGLE' CHECK (layout IN ('SINGLE', 'COLUMN', 'DOUBLE'));
ALTER TABLE screen ADD COLUMN column_text VARCHAR(40);
ALTER TABLE screen ADD COLUMN column_link VARCHAR(300);
ALTER TABLE screen DROP CONSTRAINT screen_footer_check;
ALTER TABLE screen ADD CONSTRAINT chk_screen_footer CHECK (footer IN ('NONE', 'INFO', 'TICKER', 'STORE', 'FORECAST', 'NEXT'));
ALTER TABLE screen ADD COLUMN ticker VARCHAR(400);
ALTER TABLE screen ADD COLUMN store_hours VARCHAR(40);
ALTER TABLE screen ADD COLUMN store_contact VARCHAR(30);
