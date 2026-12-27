-- Formato livre. art: o fundo e as peças, em JSON (AdArt.java).
-- BIRTHDAYS e CALENDAR são da V24. Ficam nesta lista também porque a V23 pode rodar depois dela.
ALTER TABLE ad DROP CONSTRAINT chk_ad_format;
ALTER TABLE ad ADD CONSTRAINT chk_ad_format CHECK (format IN
    ('TEXT', 'IMAGE', 'PRICE', 'TABLE', 'SHOWCASE', 'PHOTO', 'FLASH', 'QR', 'NOTICE', 'CLOCK', 'NEWS', 'FREE',
     'BIRTHDAYS', 'CALENDAR'));
ALTER TABLE ad ADD COLUMN art TEXT;

CREATE TABLE ad_art_photo (
    id           UUID PRIMARY KEY,
    ad_id        UUID NOT NULL REFERENCES ad(id) ON DELETE CASCADE,
    content_type VARCHAR(20) NOT NULL,
    data         BYTEA NOT NULL
);
CREATE INDEX idx_ad_art_photo_ad_id ON ad_art_photo(ad_id);
