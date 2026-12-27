-- Aniversariantes da empresa. De cada pessoa fica só o dia e o mês, sem o ano.
CREATE TABLE birthday (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    name            VARCHAR(40) NOT NULL,
    note            VARCHAR(30),
    day             INTEGER NOT NULL CHECK (day BETWEEN 1 AND 31),
    month           INTEGER NOT NULL CHECK (month BETWEEN 1 AND 12)
);
CREATE INDEX idx_birthday_organization_id ON birthday(organization_id);

-- FREE é o formato livre, da V23, e CALENDAR ainda vem. As duas listas são iguais para valer em qualquer ordem.
ALTER TABLE ad DROP CONSTRAINT chk_ad_format;
ALTER TABLE ad ADD CONSTRAINT chk_ad_format CHECK (format IN
    ('TEXT', 'IMAGE', 'PRICE', 'TABLE', 'SHOWCASE', 'PHOTO', 'FLASH', 'QR', 'NOTICE', 'CLOCK', 'NEWS',
     'BIRTHDAYS', 'CALENDAR', 'FREE'));
