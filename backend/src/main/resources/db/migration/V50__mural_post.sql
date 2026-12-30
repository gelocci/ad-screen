-- As fotos e os recados que chegam pelo celular. Sem approved_at, ainda espera a aprovação. Recusar ou tirar da TV apaga.
CREATE TABLE mural_post (
    id           UUID PRIMARY KEY,
    ad_id        UUID NOT NULL REFERENCES ad (id) ON DELETE CASCADE,
    content_type VARCHAR(20),
    photo        BYTEA,
    message      VARCHAR(120),
    author       VARCHAR(30),
    sent_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    approved_at  TIMESTAMPTZ,
    CHECK (photo IS NOT NULL OR message IS NOT NULL)
);
CREATE INDEX idx_mural_post_ad_id ON mural_post (ad_id);
