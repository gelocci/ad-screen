-- A fila da chamada de senha de cada anúncio. secret abre a tela de chamar no celular, sem login.
-- regular e priority são os últimos números chamados. serial cresce a cada chamada, também quando ela se repete.
-- calls tem uma chamada por linha, da mais nova para a mais antiga: "serial|A047|Guichê 2".
CREATE TABLE ticket_queue (
    ad_id     UUID PRIMARY KEY REFERENCES ad (id) ON DELETE CASCADE,
    secret    VARCHAR(40) NOT NULL UNIQUE,
    regular   INTEGER NOT NULL DEFAULT 0,
    priority  INTEGER NOT NULL DEFAULT 0,
    serial    BIGINT NOT NULL DEFAULT 0,
    calls     TEXT NOT NULL DEFAULT '',
    called_at TIMESTAMPTZ
);
