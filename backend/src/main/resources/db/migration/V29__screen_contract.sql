-- A TV é cadastrada antes de ser paga (INACTIVE) e antes de ter aparelho. Ao ler o QR code, o aparelho assume o lugar dela.
ALTER TABLE screen ADD COLUMN awaiting_device BOOLEAN NOT NULL DEFAULT FALSE;

-- Cartões de demonstração. O número completo e o código de segurança não passam pelo sistema.
CREATE TABLE payment_card (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    brand           VARCHAR(20) NOT NULL,
    last_digits     VARCHAR(4) NOT NULL,
    expires         VARCHAR(5) NOT NULL,
    in_use          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (organization_id, brand, last_digits)
);

-- "Pix" ou "Visa final 4242". Nulo nas contratações sem a etapa de pagamento.
ALTER TABLE point_request ADD COLUMN paid_with VARCHAR(40);
