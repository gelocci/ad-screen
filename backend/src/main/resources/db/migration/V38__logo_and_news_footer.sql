-- O logo é da organização, e cada TV escolhe se mostra na coluna. logo_version muda a cada troca do arquivo.
ALTER TABLE organization ADD COLUMN logo_version UUID;

CREATE TABLE organization_logo (
    organization_id UUID PRIMARY KEY REFERENCES organization(id) ON DELETE CASCADE,
    content_type    VARCHAR(20) NOT NULL,
    data            BYTEA NOT NULL
);

ALTER TABLE screen ADD COLUMN column_logo BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE screen ADD COLUMN column_forecast BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE screen DROP CONSTRAINT chk_screen_footer;
ALTER TABLE screen ADD CONSTRAINT chk_screen_footer
    CHECK (footer IN ('NONE', 'INFO', 'TICKER', 'NEWS', 'STORE', 'FORECAST', 'NEXT'));
