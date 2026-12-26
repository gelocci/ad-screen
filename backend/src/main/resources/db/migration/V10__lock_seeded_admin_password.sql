-- A senha do admin criado na V9 é pública no repositório. Bloqueia a conta enquanto ela
-- ainda usa essa senha; quem já trocou não é afetado. Uma nova vem de ADMIN_PASSWORD.
UPDATE refresh_token SET revoked = TRUE
WHERE user_id IN (
    SELECT id FROM app_user
    WHERE password_hash = '$2a$10$3UH/RD9kvaGDmS4yiwV8I.Vf054y.dxsuc.6zxO/0tgHQuU.WvgVW'
);

UPDATE app_user SET password_hash = '!'
WHERE password_hash = '$2a$10$3UH/RD9kvaGDmS4yiwV8I.Vf054y.dxsuc.6zxO/0tgHQuU.WvgVW';
