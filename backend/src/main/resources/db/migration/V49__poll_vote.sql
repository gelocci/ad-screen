-- Os votos das enquetes. question é a pergunta sem acentos nem pontuação: outra pergunta começa do zero, e corrigir uma vírgula não.
-- voter é um número ao acaso que fica no celular, para cada um votar uma vez.
CREATE TABLE poll_vote (
    ad_id    UUID NOT NULL REFERENCES ad (id) ON DELETE CASCADE,
    question VARCHAR(80) NOT NULL,
    voter    UUID NOT NULL,
    answer   VARCHAR(30) NOT NULL,
    voted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (ad_id, question, voter)
);
