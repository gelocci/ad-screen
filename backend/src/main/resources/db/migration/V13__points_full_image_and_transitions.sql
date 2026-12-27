-- Preço do ponto (uma TV). Sem valor, o sistema mostra "a combinar".
CREATE TABLE point_pricing (
    id                INTEGER PRIMARY KEY CHECK (id = 1),
    monthly_cents     INTEGER CHECK (monthly_cents BETWEEN 1 AND 10000000),
    discount_every    INTEGER NOT NULL DEFAULT 3 CHECK (discount_every BETWEEN 2 AND 100),
    discount_percent  INTEGER NOT NULL DEFAULT 0 CHECK (discount_percent BETWEEN 0 AND 100)
);
INSERT INTO point_pricing (id) VALUES (1);

-- Pedido de pontos feito pelo próprio estabelecimento. Vale depois que o AdScreen libera.
CREATE TABLE point_request (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    quantity        INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 100),
    -- mensalidade mostrada a quem pediu, já com os pontos que tinha; nulo se era "a combinar"
    quoted_cents    BIGINT,
    status          VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'DECLINED')),
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE UNIQUE INDEX uq_point_request_pending ON point_request(organization_id) WHERE status = 'PENDING';
CREATE INDEX idx_point_request_organization ON point_request(organization_id, created_at);

-- A imagem do próprio cliente ocupa a tela inteira, sem o texto do AdScreen.
ALTER TABLE ad ADD COLUMN full_screen BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE screen ADD COLUMN transition VARCHAR(20) NOT NULL DEFAULT 'FADE';
