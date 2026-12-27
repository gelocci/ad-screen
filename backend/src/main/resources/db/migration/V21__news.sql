-- Notícias do dia. topics: assuntos escolhidos, separados por vírgula. Nulo passa todos.
ALTER TABLE ad DROP CONSTRAINT chk_ad_format;
ALTER TABLE ad ADD CONSTRAINT chk_ad_format CHECK (format IN
    ('TEXT', 'IMAGE', 'PRICE', 'TABLE', 'SHOWCASE', 'PHOTO', 'FLASH', 'QR', 'NOTICE', 'CLOCK', 'NEWS'));
ALTER TABLE ad ADD COLUMN topics VARCHAR(600);
