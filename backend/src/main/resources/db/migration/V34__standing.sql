-- TV em pé ou deitada: para qual delas o anúncio é, e como cada TV está na parede.
ALTER TABLE ad ADD COLUMN standing BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE screen ADD COLUMN mount VARCHAR(20) NOT NULL DEFAULT 'LYING';

-- No painel de TVs em pé os anúncios já passavam em pé. O formato livre tem as peças no
-- lugar da tela deitada, e o que também passa em outra TV continua sendo o de TV deitada.
UPDATE ad SET standing = TRUE
WHERE format <> 'FREE'
  AND EXISTS (SELECT 1 FROM ad_placement p WHERE p.ad_id = ad.id)
  AND NOT EXISTS (
    SELECT 1 FROM ad_placement p JOIN screen s ON s.id = p.screen_id LEFT JOIN wall w ON w.id = s.wall_id
    WHERE p.ad_id = ad.id AND w.shape IS DISTINCT FROM 'STANDING');
