-- Preço combinado com um estabelecimento. Campo vazio segue o padrão de point_pricing.
CREATE TABLE organization_pricing (
    organization_id   UUID PRIMARY KEY REFERENCES organization(id) ON DELETE CASCADE,
    monthly_cents     INTEGER CHECK (monthly_cents BETWEEN 1 AND 10000000),
    discount_every    INTEGER CHECK (discount_every BETWEEN 2 AND 100),
    discount_percent  INTEGER CHECK (discount_percent BETWEEN 0 AND 100)
);
