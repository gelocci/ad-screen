-- Desconto por tempo contratado, em %. Soma com o desconto por número de TVs.
ALTER TABLE point_pricing
    ADD COLUMN discount_1_month   INTEGER NOT NULL DEFAULT 0  CHECK (discount_1_month BETWEEN 0 AND 100),
    ADD COLUMN discount_3_months  INTEGER NOT NULL DEFAULT 5  CHECK (discount_3_months BETWEEN 0 AND 100),
    ADD COLUMN discount_6_months  INTEGER NOT NULL DEFAULT 10 CHECK (discount_6_months BETWEEN 0 AND 100),
    ADD COLUMN discount_12_months INTEGER NOT NULL DEFAULT 15 CHECK (discount_12_months BETWEEN 0 AND 100);

ALTER TABLE organization_pricing
    ADD COLUMN discount_1_month   INTEGER CHECK (discount_1_month BETWEEN 0 AND 100),
    ADD COLUMN discount_3_months  INTEGER CHECK (discount_3_months BETWEEN 0 AND 100),
    ADD COLUMN discount_6_months  INTEGER CHECK (discount_6_months BETWEEN 0 AND 100),
    ADD COLUMN discount_12_months INTEGER CHECK (discount_12_months BETWEEN 0 AND 100);

-- Nulo quando o preço era "a combinar" e nas contratações de antes. Daqui em diante, added_cents é o total pago à vista.
ALTER TABLE point_request ADD COLUMN months INTEGER CHECK (months IN (1, 3, 6, 12));

-- Até quando vale cada TV paga. Sem TV, a vaga continua paga e espera outra. As contratadas sem prazo não têm linha aqui.
CREATE TABLE screen_term (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    screen_id       UUID UNIQUE REFERENCES screen(id) ON DELETE SET NULL,
    paid_until      DATE NOT NULL
);
CREATE INDEX idx_screen_term_organization ON screen_term(organization_id, paid_until);
