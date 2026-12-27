-- Os pontos passam a valer na hora. O que estava esperando liberação entra agora.
UPDATE organization o
   SET screen_limit = LEAST(o.screen_limit + r.quantity, 500)
  FROM point_request r
 WHERE r.organization_id = o.id AND r.status = 'PENDING';

UPDATE point_request SET status = 'APPROVED' WHERE status = 'PENDING';
