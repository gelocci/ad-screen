-- O anúncio animado: o efeito, como a palavra e o selo entram, e se a foto é um recorte, sem fundo.
ALTER TABLE ad DROP CONSTRAINT chk_ad_format;
ALTER TABLE ad ADD CONSTRAINT chk_ad_format CHECK (format IN
    ('TEXT', 'IMAGE', 'PRICE', 'TABLE', 'SHOWCASE', 'MENU', 'PHOTO', 'FLASH', 'QR', 'NOTICE', 'CLOCK', 'NEWS', 'FREE',
     'BIRTHDAYS', 'CALENDAR', 'MOTION'));
ALTER TABLE ad ADD COLUMN motion_effect VARCHAR(20);
ALTER TABLE ad ADD COLUMN motion_title VARCHAR(20);
ALTER TABLE ad ADD COLUMN motion_badge VARCHAR(20);
ALTER TABLE ad ADD COLUMN motion_cutout BOOLEAN;
