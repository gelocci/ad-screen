-- O cadastro da TV: onde ela fica, o número que ela mostra ao ser identificada e o horário em que passa anúncios.
ALTER TABLE screen ADD COLUMN place VARCHAR(60);
ALTER TABLE screen ADD COLUMN number INTEGER;
ALTER TABLE screen ADD COLUMN opens_at TIME;
ALTER TABLE screen ADD COLUMN closes_at TIME;
-- Até quando a TV mostra o número dela.
ALTER TABLE screen ADD COLUMN identify_until TIMESTAMPTZ;

UPDATE screen s SET number = n.number
FROM (SELECT id, row_number() OVER (PARTITION BY organization_id ORDER BY created_at, id) AS number
      FROM screen WHERE organization_id IS NOT NULL) n
WHERE s.id = n.id;

CREATE UNIQUE INDEX uq_screen_number ON screen (organization_id, number);
ALTER TABLE screen ADD CONSTRAINT chk_screen_hours CHECK ((opens_at IS NULL) = (closes_at IS NULL) AND opens_at <> closes_at);
