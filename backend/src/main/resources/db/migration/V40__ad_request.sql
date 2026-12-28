-- Pedido para a equipe do AdScreen criar um anúncio: é uma mensagem com a posição da TV e fotos.
ALTER TABLE contact_message ADD COLUMN ad_standing BOOLEAN;

CREATE TABLE contact_photo (
    id            UUID PRIMARY KEY,
    message_id    UUID NOT NULL REFERENCES contact_message(id) ON DELETE CASCADE,
    position      INTEGER NOT NULL,
    content_type  VARCHAR(20) NOT NULL,
    data          BYTEA NOT NULL
);
CREATE INDEX idx_contact_photo_message ON contact_photo(message_id, position);
