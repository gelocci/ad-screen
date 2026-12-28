-- O vídeo de "Minha imagem ou vídeo". video_seconds: quanto ele dura.
ALTER TABLE ad ADD COLUMN video_version UUID;
ALTER TABLE ad ADD COLUMN video_seconds INTEGER CHECK (video_seconds BETWEEN 1 AND 60);

CREATE TABLE ad_video (
    ad_id UUID PRIMARY KEY REFERENCES ad(id) ON DELETE CASCADE,
    data  BYTEA NOT NULL
);
-- O vídeo já vem comprimido. Sem comprimir de novo, dá para ler um pedaço sem abrir o resto.
ALTER TABLE ad_video ALTER COLUMN data SET STORAGE EXTERNAL;
