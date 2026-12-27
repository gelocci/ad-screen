-- Conta da pessoa no Gelocci Auth (o "sub" do Keycloak). Vazio até o primeiro acesso por lá.
ALTER TABLE app_user ADD COLUMN login_id VARCHAR(255);
CREATE UNIQUE INDEX uk_app_user_login_id ON app_user (login_id);
