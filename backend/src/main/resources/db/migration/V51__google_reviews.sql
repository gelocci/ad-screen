-- Serviço à parte, como o trânsito: as avaliações do Google nos anúncios. Elas não são guardadas aqui, por regra do Google.
ALTER TABLE organization ADD COLUMN google_reviews BOOLEAN NOT NULL DEFAULT FALSE;
