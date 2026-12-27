#!/usr/bin/env bash
# Liga o endereço de cada organização: padaria-da-bia.adscreen.gelocci.com.br.
# Antes, na Cloudflare: registro *.adscreen com o mesmo IP do adscreen e o proxy desligado (nuvem cinza).
# Rode no servidor: bash ~/ad-screen/deploy/ligar-enderecos.sh
set -euo pipefail
cd "$(dirname "$0")"
AUTH="${AUTH_DIR:-$HOME/authenticator}"
DOMINIO=adscreen.gelocci.com.br
TESTE="teste-de-endereco.$DOMINIO"
SITE="$AUTH/sites/adscreen.caddy"
[ -f "$SITE" ] || { echo "não achei $SITE; rode antes o primeira-vez.sh" >&2; exit 1; }

ip=$(getent ahostsv4 "$DOMINIO" | awk 'NR==1{print $1}')
ip_teste=$(getent ahostsv4 "$TESTE" | awk 'NR==1{print $1}' || true)
if [ -z "$ip_teste" ] || [ "$ip" != "$ip_teste" ]; then
  echo "O *.adscreen ainda não aponta para este servidor (esperava $ip, veio ${ip_teste:-nada})." >&2
  echo "Confira o registro na Cloudflare: nome *.adscreen, mesmo IP do adscreen, proxy desligado. Nada foi mudado." >&2
  exit 1
fi

echo "==> Caddy"
antes=$(mktemp)
cp "$SITE" "$antes"
cp caddy/adscreen.caddy "$SITE"
voltar() {
  cp "$antes" "$SITE"
  (cd "$AUTH" && docker compose restart caddy)
  echo "$1 A configuração anterior voltou, e nada mudou no AdScreen." >&2
  exit 1
}
# confere antes de reiniciar: um erro aqui derrubaria todos os sites do servidor
if ! saida=$(cd "$AUTH" && docker compose exec -T caddy caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile 2>&1); then
  cp "$antes" "$SITE"
  echo "$saida" | tail -5 >&2
  echo "o Caddy recusou a configuração nova; ela foi retirada e os sites seguem no ar" >&2
  exit 1
fi
(cd "$AUTH" && docker compose restart caddy)

echo "==> certificado (leva até 3 minutos)"
pronto=
for _ in $(seq 1 36); do
  if curl -sS -o /dev/null -m 5 "https://$TESTE/css/app.css" 2>/dev/null; then pronto=1; break; fi
  sleep 5
done
[ -n "$pronto" ] || voltar "O certificado de *.$DOMINIO não saiu."

echo "==> AdScreen"
sed -i '/^ORGANIZATION_DOMAIN=/d' .env
echo "ORGANIZATION_DOMAIN=$DOMINIO" >> .env
docker compose -f docker-compose.prod.yml --env-file .env up -d
echo "Pronto. Entre em https://$DOMINIO/login e você cai no endereço da sua organização."
