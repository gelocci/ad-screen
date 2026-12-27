-- Toda TV paga vence. As contratadas antes das tarifas ganham um mês a partir de hoje.
INSERT INTO screen_term (id, organization_id, screen_id, paid_until, months, due_day)
SELECT gen_random_uuid(), s.organization_id, s.id, (d.today + INTERVAL '1 month')::date, 1, EXTRACT(DAY FROM d.today)
FROM screen s, (SELECT (now() AT TIME ZONE 'America/Sao_Paulo')::date AS today) d
WHERE s.organization_id IS NOT NULL AND s.status = 'ACTIVE'
  AND NOT EXISTS (SELECT 1 FROM screen_term t WHERE t.screen_id = s.id);

-- As vagas pagas que ainda não têm TV.
INSERT INTO screen_term (id, organization_id, paid_until, months, due_day)
SELECT gen_random_uuid(), o.id, (d.today + INTERVAL '1 month')::date, 1, EXTRACT(DAY FROM d.today)
FROM organization o
CROSS JOIN (SELECT (now() AT TIME ZONE 'America/Sao_Paulo')::date AS today) d
CROSS JOIN LATERAL generate_series(1, o.screen_limit - (SELECT count(*) FROM screen_term t WHERE t.organization_id = o.id)::int);
