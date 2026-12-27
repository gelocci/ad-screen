-- Uma TV cadastrada numa vaga que já estava paga não passa mais pelo pagamento: fica ativa, esperando só o aparelho.
-- Daqui em diante, INACTIVE é sempre uma TV por pagar.
UPDATE screen SET status = 'ACTIVE'
FROM (
    SELECT s.id, ROW_NUMBER() OVER (PARTITION BY s.organization_id ORDER BY s.number) AS place,
           o.screen_limit - (SELECT COUNT(*) FROM screen a WHERE a.organization_id = o.id AND a.status = 'ACTIVE') AS free
    FROM screen s JOIN organization o ON o.id = s.organization_id
    WHERE s.status = 'INACTIVE' AND s.awaiting_device
) paid
WHERE screen.id = paid.id AND paid.place <= paid.free;
