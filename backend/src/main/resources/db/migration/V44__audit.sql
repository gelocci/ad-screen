-- Quem fez o quê. Guarda os nomes, sem chave estrangeira, porque o registro continua depois que a pessoa ou a organização some.
CREATE TABLE audit_entry (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    happened_at       TIMESTAMPTZ NOT NULL,
    who_name          VARCHAR(255) NOT NULL,
    who_email         VARCHAR(255),
    organization_id   UUID,
    organization_name VARCHAR(255),
    kind              VARCHAR(20) NOT NULL,
    text              VARCHAR(300) NOT NULL,
    detail            TEXT,
    subject_id        UUID
);
CREATE INDEX idx_audit_entry_time ON audit_entry (happened_at DESC);
CREATE INDEX idx_audit_entry_organization ON audit_entry (organization_id, happened_at DESC);
