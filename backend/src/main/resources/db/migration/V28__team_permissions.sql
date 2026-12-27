-- O que cada pessoa pode na organização. OWNER e ADMIN são administradores e podem tudo; para os outros vale a lista.
ALTER TABLE organization_user ADD COLUMN permissions VARCHAR(100) NOT NULL DEFAULT '';
ALTER TABLE organization_user ADD COLUMN monthly_limit_cents INTEGER CHECK (monthly_limit_cents >= 0);
UPDATE organization_user SET permissions = 'ADS' WHERE role = 'EDITOR';

-- Convite por e-mail. A pessoa entra na organização quando aceita; aí o convite some.
CREATE TABLE organization_invite (
    id                  UUID PRIMARY KEY,
    organization_id     UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    name                VARCHAR(255) NOT NULL,
    email               VARCHAR(255) NOT NULL,
    administrator       BOOLEAN NOT NULL,
    permissions         VARCHAR(100) NOT NULL DEFAULT '',
    monthly_limit_cents INTEGER CHECK (monthly_limit_cents >= 0),
    token_hash          VARCHAR(64) NOT NULL UNIQUE,
    expires_at          TIMESTAMP NOT NULL,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (organization_id, email)
);

-- Quem contratou e quanto a mensalidade subiu, para o limite de cada pessoa.
ALTER TABLE point_request ADD COLUMN requested_by UUID REFERENCES app_user(id) ON DELETE SET NULL;
ALTER TABLE point_request ADD COLUMN added_cents BIGINT;
CREATE INDEX idx_point_request_requested_by ON point_request(requested_by);
