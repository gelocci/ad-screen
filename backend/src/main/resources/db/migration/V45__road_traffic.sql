-- O endereço da TV é a partida do trânsito por região.
ALTER TABLE screen ADD COLUMN address VARCHAR(160);
-- Serviço à parte: só vê o trânsito a organização que o dono do AdScreen liberou.
ALTER TABLE organization ADD COLUMN road_traffic BOOLEAN NOT NULL DEFAULT FALSE;
