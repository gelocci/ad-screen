#!/usr/bin/env bash
# Põe o AdScreen no ar no servidor gelocci-01. Rode como gerson; pode rodar de novo sem estragar nada.
#   git clone https://github.com/gelocci/ad-screen.git ~/ad-screen && bash ~/ad-screen/deploy/primeira-vez.sh
set -euo pipefail
cd "$(dirname "$0")"
AUTH="${AUTH_DIR:-$HOME/authenticator}"
COMPOSE=(docker compose -f docker-compose.prod.yml --env-file .env)
[ -d "$AUTH/sites" ] || { echo "não achei $AUTH/sites: o Caddy do servidor mora no gelocci/authenticator" >&2; exit 1; }

if [ -z "$(docker ps -aq --filter name=adscreen-app-1)" ] && curl -s -o /dev/null -m 3 http://127.0.0.1:3300; then
  echo "a porta 3300 já está em uso por outro app; troque em docker-compose.prod.yml, caddy/adscreen.caddy e adscreen-deploy/" >&2
  exit 1
fi

echo "==> segredos"
./gerar-env.sh

echo "==> login no Gelocci Auth"
if ! grep -q '^KEYCLOAK_CLIENT_SECRET=.' .env; then
  # se a senha do admin do Keycloak mudou no painel, este script pergunta
  "$AUTH/criar-client.sh" gelocci-adscreen "AdScreen" adscreen.gelocci.com.br "$(pwd)/.env"
fi
sed -i '/^LOGIN_CENTRAL=/d' .env
echo 'LOGIN_CENTRAL=true' >> .env

echo "==> app e banco (a primeira vez leva alguns minutos)"
APP_VERSAO="$(git rev-parse --short HEAD) de $(date -d @"$(git log -1 --format=%ct)" '+%d/%m %H:%M')"
export APP_VERSAO
"${COMPOSE[@]}" up -d --build
no_ar=
for _ in $(seq 1 60); do
  if curl -fsS http://127.0.0.1:3300/actuator/health 2>/dev/null | grep '"status":"UP"' >/dev/null; then no_ar=1; break; fi
  sleep 3
done
[ -n "$no_ar" ] || { echo "o app não respondeu. Veja: ${COMPOSE[*]} logs app" >&2; exit 1; }

echo "==> adscreen.gelocci.com.br no Caddy"
cp caddy/adscreen.caddy "$AUTH/sites/adscreen.caddy"
cd "$AUTH"
# confere antes de reiniciar: um erro aqui derrubaria todos os sites do servidor
if ! saida=$(docker compose exec -T caddy caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile 2>&1); then
  rm -f sites/adscreen.caddy
  echo "$saida" | tail -5 >&2
  echo "o Caddy recusou a configuração nova; ela foi retirada e os outros sites seguem no ar" >&2
  exit 1
fi
docker compose restart caddy
cd - >/dev/null

echo "==> deploy automático"
sudo bash adscreen-deploy/instalar.sh

echo
echo "Pronto: https://adscreen.gelocci.com.br"
echo "Entre com a sua conta gelocci: $(sed -n 's/^PLATFORM_ADMINS=//p' .env)"
