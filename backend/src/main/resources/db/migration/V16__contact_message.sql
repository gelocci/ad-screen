-- Mensagens do fale conosco. Quem escreve não precisa ter conta; quem responde é uma pessoa do AdScreen.
CREATE TABLE contact_message (
    id          UUID PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    reply_to    VARCHAR(160) NOT NULL,
    body        VARCHAR(2000) NOT NULL,
    answered    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_contact_message_queue ON contact_message(answered, created_at DESC);
