-- O último sinal de cada TV e o anúncio que ela tem na tela. Fica fora de screen porque muda a cada poucos segundos.
CREATE TABLE screen_signal (
    screen_id UUID PRIMARY KEY REFERENCES screen (id) ON DELETE CASCADE,
    seen_at   TIMESTAMPTZ NOT NULL,
    ad_id     UUID
);
