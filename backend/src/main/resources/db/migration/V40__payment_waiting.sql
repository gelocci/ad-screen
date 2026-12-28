-- O pagamento passa a ter espera: o Pix até a pessoa pagar, e o cartão novo enquanto ela está na página do serviço.
DROP INDEX uq_point_request_pending;
ALTER TABLE point_request
    -- o copia e cola do Pix
    ADD COLUMN pix_code   VARCHAR(600),
    -- até quando dá para pagar
    ADD COLUMN expires_at TIMESTAMP,
    -- liga ou desliga a renovação automática destas TVs quando for pago; nulo não muda
    ADD COLUMN automatic  BOOLEAN;

-- As TVs de cada pagamento. Sem chave para screen: a TV pode ser excluída antes de o Pix cair.
CREATE TABLE point_request_screen (
    request_id UUID NOT NULL REFERENCES point_request(id) ON DELETE CASCADE,
    screen_id  UUID NOT NULL,
    PRIMARY KEY (request_id, screen_id)
);
