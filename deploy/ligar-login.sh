#!/usr/bin/env bash
# Liga o login pelo Gelocci Auth, com a tela colorida do AdScreen, e o envio dos convites por e-mail.
# Quem já tem conta aqui continua com tudo: a conta de lá é ligada à daqui pelo e-mail confirmado.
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

echo "==> tela de login (o Keycloak reinicia: os outros apps ficam cerca de um minuto sem login)"
git -C "$AUTH" pull -q --ff-only
[ -x "$AUTH/tema-do-client.sh" ] || { echo "o gelocci/authenticator ainda não tem a tela do AdScreen; junte o PR dela antes" >&2; exit 1; }
(cd "$AUTH" && docker compose up -d keycloak)
esperar http://127.0.0.1:8081/realms/gelocci '"realm":"gelocci"' \
  || { echo "o Keycloak não respondeu. Veja: cd $AUTH && docker compose logs keycloak. No AdScreen nada mudou." >&2; exit 1; }

echo "==> AdScreen no Gelocci Auth"
if ! grep -q '^KEYCLOAK_CLIENT_SECRET=.' .env; then
  "$AUTH/criar-client.sh" gelocci-adscreen "AdScreen" adscreen.gelocci.com.br "$(pwd)/.env"
fi
"$AUTH/tema-do-client.sh" gelocci-adscreen adscreen
sed -i '/^LOGIN_CENTRAL=/d' .env
echo 'LOGIN_CENTRAL=true' >> .env

APP_VERSAO="$(git rev-parse --short HEAD) de $(date -d @"$(git log -1 --format=%ct)" '+%d/%m %H:%M')"
export APP_VERSAO
subir() { docker compose -f docker-compose.prod.yml --env-file .env up -d; }
echo "==> e-mail e AdScreen"
email=ligado
./ligar-email.sh || { email="desligado (o painel continua mostrando o link do convite)"; subir; }
if ! esperar http://127.0.0.1:3300/actuator/health '"status":"UP"'; then
  sed -i 's/^LOGIN_CENTRAL=.*/LOGIN_CENTRAL=false/' .env
  subir
  echo "o AdScreen não subiu com o login novo; voltei para o de antes." >&2
  exit 1
fi
echo
echo "Pronto. Entre em https://adscreen.gelocci.com.br/login"
echo "Quem administra o AdScreen inteiro: $(sed -n 's/^PLATFORM_ADMINS=//p' .env)"
echo "E-mail: $email"
