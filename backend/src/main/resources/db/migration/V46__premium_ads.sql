-- Os anúncios premium: um formato para cada cena. neon é o desenho do letreiro.
ALTER TABLE ad DROP CONSTRAINT chk_ad_format;
ALTER TABLE ad ADD CONSTRAINT chk_ad_format CHECK (format IN
    ('TEXT', 'IMAGE', 'PRICE', 'TABLE', 'SHOWCASE', 'MENU', 'PHOTO', 'FLASH', 'QR', 'NOTICE', 'CLOCK', 'NEWS', 'FREE',
     'BIRTHDAYS', 'CALENDAR', 'MOTION', 'SKY', 'STAGE', 'FIREWORKS', 'FLAPS', 'CAROUSEL', 'NEON'));
ALTER TABLE ad ADD COLUMN neon VARCHAR(20);
-- Serviço à parte, como o trânsito.
ALTER TABLE organization ADD COLUMN premium_ads BOOLEAN NOT NULL DEFAULT FALSE;
