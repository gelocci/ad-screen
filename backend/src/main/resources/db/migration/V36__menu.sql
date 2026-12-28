-- O cardápio, com o destaque andando pelos produtos. item_seconds: quanto tempo ele fica em cada um.
ALTER TABLE ad DROP CONSTRAINT chk_ad_format;
ALTER TABLE ad ADD CONSTRAINT chk_ad_format CHECK (format IN
    ('TEXT', 'IMAGE', 'PRICE', 'TABLE', 'SHOWCASE', 'MENU', 'PHOTO', 'FLASH', 'QR', 'NOTICE', 'CLOCK', 'NEWS', 'FREE',
     'BIRTHDAYS', 'CALENDAR'));
ALTER TABLE ad ADD COLUMN item_seconds INTEGER CHECK (item_seconds BETWEEN 3 AND 8);
