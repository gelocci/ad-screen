-- O que a TV conta de si a cada sinal, para o AdScreen saber como ela está e por que saiu do ar.
ALTER TABLE screen_signal
    ADD COLUMN shown_since TIMESTAMPTZ,  -- desde quando o anúncio está na tela
    ADD COLUMN page        VARCHAR(40),  -- muda a cada vez que a página da TV é aberta
    ADD COLUMN opened_at   TIMESTAMPTZ,
    ADD COLUMN browser     VARCHAR(300),
    ADD COLUMN size        VARCHAR(20),
    ADD COLUMN trip_ms     INTEGER,
    ADD COLUMN alerted_at  TIMESTAMPTZ;  -- a organização já foi avisada desta queda

-- Desde quando há histórico. Fica na TV porque o último sinal some na troca de aparelho.
ALTER TABLE screen ADD COLUMN monitored_since TIMESTAMPTZ;
UPDATE screen SET monitored_since = now() WHERE id IN (SELECT screen_id FROM screen_signal);

-- Cada vez que a TV ficou sem dar sinal. O horário de funcionamento é o daquele dia: mudar depois não muda o passado.
CREATE TABLE screen_outage (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    screen_id  UUID NOT NULL REFERENCES screen (id) ON DELETE CASCADE,
    started_at TIMESTAMPTZ NOT NULL,
    ended_at   TIMESTAMPTZ NOT NULL,
    reason     VARCHAR(20) NOT NULL,
    opens_at   TIME,
    closes_at  TIME
);
CREATE INDEX idx_screen_outage_screen ON screen_outage (screen_id, ended_at);

-- Quantas vezes cada anúncio passou, por dia do local.
CREATE TABLE screen_play (
    screen_id UUID NOT NULL REFERENCES screen (id) ON DELETE CASCADE,
    ad_id     UUID NOT NULL REFERENCES ad (id) ON DELETE CASCADE,
    day       DATE NOT NULL,
    times     INTEGER NOT NULL,
    PRIMARY KEY (screen_id, ad_id, day)
);

-- Quando o servidor estava no ar pela última vez: uma atualização do sistema não conta como queda das TVs.
CREATE TABLE server_pulse (
    id      INTEGER PRIMARY KEY CHECK (id = 1),
    seen_at TIMESTAMPTZ NOT NULL
);

-- Aviso por e-mail quando uma TV sai do ar. Nulo: desligado.
ALTER TABLE organization ADD COLUMN alert_minutes INTEGER CHECK (alert_minutes IN (10, 30, 60));
ALTER TABLE organization_user ADD COLUMN gets_alerts BOOLEAN NOT NULL DEFAULT FALSE;
