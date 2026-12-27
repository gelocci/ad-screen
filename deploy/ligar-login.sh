#!/usr/bin/env bash
# Liga o login pelo Keycloak do gelocci/authenticator, em um realm só do AdScreen (contas separadas dos outros apps),
# e os e-mails: convites, confirmação de conta e troca de senha.
# Quem já tinha conta aqui cria a de lá com o mesmo e-mail, e as organizações continuam sendo dela.
# Rode no servidor: bash ~/ad-screen/deploy/ligar-login.sh   (pode rodar de novo)
set -euo pipefail
cd "$(dirname "$0")"
AUTH="${AUTH_DIR:-$HOME/authenticator}"
[ -f .env ] || { echo "não achei deploy/.env; rode antes o primeira-vez.sh" >&2; exit 1; }
grep -q '^PLATFORM_ADMINS=.' .env || ./gerar-env.sh
esperar() { # endereço, texto que a resposta precisa ter
  for _ in $(seq 1 60); do
    if curl -fsS -m 5 "$1" 2>/dev/null | grep "$2" >/dev/null; then return 0; fi
    sleep 3
  done
  return 1
}
# se um deploy estiver no meio, espera ele acabar
if sudo test -e /run/adscreen-deploy.lock; then sudo flock /run/adscreen-deploy.lock true; fi

git -C "$AUTH" pull -q --ff-only
[ -x "$AUTH/email-do-realm.sh" ] || { echo "o gelocci/authenticator ainda não tem o realm do AdScreen; junte o PR dele antes" >&2; exit 1; }

echo "==> e-mail"
# sem e-mail ninguém confirma a conta nova, então o login não liga
./ligar-email.sh || { echo "Sem o e-mail o login novo não liga. O login continua como estava." >&2; exit 1; }

echo "==> contas do AdScreen (o Keycloak reinicia: os outros apps ficam cerca de um minuto sem login)"
# é na subida que ele cria o realm que ainda não existe
(cd "$AUTH" && docker compose up -d --force-recreate keycloak)
esperar http://127.0.0.1:8081/realms/adscreen '"realm":"adscreen"' \
  || { echo "o Keycloak não respondeu com o realm adscreen. Veja: cd $AUTH && docker compose logs keycloak. O login do AdScreen não mudou." >&2; exit 1; }
"$AUTH/email-do-realm.sh" adscreen "AdScreen" .env
REALM=adscreen "$AUTH/criar-client.sh" gelocci-adscreen "AdScreen" adscreen.gelocci.com.br "$(pwd)/.env"
# o endereço https://auth.gelocci.com.br/realms/adscreen/broker/google/endpoint precisa estar na credencial, no Google Cloud
REALM=adscreen "$AUTH/login-google.sh" --do-gelocci || echo "o login segue sem o botão do Google"
sed -i '/^LOGIN_CENTRAL=/d' .env
echo 'LOGIN_CENTRAL=true' >> .env

echo "==> AdScreen"
APP_VERSAO="$(git rev-parse --short HEAD) de $(date -d @"$(git log -1 --format=%ct)" '+%d/%m %H:%M')"
export APP_VERSAO
subir() { docker compose -f docker-compose.prod.yml --env-file .env up -d; }
subir
if ! esperar http://127.0.0.1:3300/actuator/health '"status":"UP"'; then
  sed -i 's/^LOGIN_CENTRAL=.*/LOGIN_CENTRAL=false/' .env
  subir
  echo "o AdScreen não subiu com o login novo; voltei para o de antes." >&2
  exit 1
fi
echo
echo "Pronto. Em https://adscreen.gelocci.com.br/login, clique em Criar conta e use o e-mail que você já usa no AdScreen."
echo "Quem administra o AdScreen inteiro: $(sed -n 's/^PLATFORM_ADMINS=//p' .env)"
