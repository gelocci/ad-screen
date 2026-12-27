-- Renovação das TVs pagas.
ALTER TABLE screen_term
    ADD COLUMN months        INTEGER CHECK (months IN (1, 3, 6, 12)),
    ADD COLUMN due_day       INTEGER CHECK (due_day BETWEEN 1 AND 31),
    ADD COLUMN renew_card_id UUID REFERENCES payment_card(id) ON DELETE SET NULL,
    ADD COLUMN notified_for  DATE;

-- As que já existem foram pagas há pouco, então o que falta mostra o tempo contratado.
UPDATE screen_term SET
    due_day = EXTRACT(DAY FROM paid_until),
    months = CASE WHEN paid_until - CURRENT_DATE <= 31 THEN 1
                  WHEN paid_until - CURRENT_DATE <= 92 THEN 3
                  WHEN paid_until - CURRENT_DATE <= 184 THEN 6
                  ELSE 12 END;
ALTER TABLE screen_term ALTER COLUMN months SET NOT NULL, ALTER COLUMN due_day SET NOT NULL;

-- Quantas das TVs do pagamento já eram da organização.
ALTER TABLE point_request ADD COLUMN renewed INTEGER NOT NULL DEFAULT 0 CHECK (renewed >= 0);
