-- Quantas TVs o dono do AdScreen habilitou para o estabelecimento.
ALTER TABLE organization ADD COLUMN screen_limit INTEGER NOT NULL DEFAULT 0;
ALTER TABLE organization ADD CONSTRAINT chk_organization_screen_limit CHECK (screen_limit BETWEEN 0 AND 500);

-- Quem já tinha TVs ativadas continua com elas.
UPDATE organization o
SET screen_limit = LEAST(500, (SELECT COUNT(*) FROM screen s WHERE s.organization_id = o.id));

-- Link de primeiro acesso, em que a pessoa cria a própria senha. Só o hash fica no banco.
ALTER TABLE app_user ADD COLUMN invite_hash VARCHAR(64) UNIQUE;
ALTER TABLE app_user ADD COLUMN invite_expires_at TIMESTAMP WITH TIME ZONE;
