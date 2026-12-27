#!/usr/bin/env bash
# Liga a temperatura no rodapé das TVs, com a mesma chave do OpenWeather que o Digest usa.
# Rode no servidor: bash ~/ad-screen/deploy/ligar-clima.sh
set -euo pipefail
cd "$(dirname "$0")"
umask 077
DIGEST_ENV="${DIGEST_ENV:-/etc/digest/digest.env}"
chave=""
if sudo test -f "$DIGEST_ENV"; then
  chave=$(sudo sed -n 's/^OPENWEATHER_API_KEY=//p' "$DIGEST_ENV" | tail -1 | tr -d "\"' \r")
fi
if [ -z "$chave" ]; then
  echo "não achei a chave em $DIGEST_ENV"
  read -rsp "Cole a OPENWEATHER_API_KEY do Digest: " chave; echo
fi
[[ "$chave" =~ ^[0-9A-Za-z]+$ ]] || { echo "essa chave não parece válida; nada foi mudado" >&2; exit 1; }
sed -i '/^OPENWEATHER_API_KEY=/d' .env
echo "OPENWEATHER_API_KEY=$chave" >> .env
docker compose -f docker-compose.prod.yml --env-file .env up -d
echo "Pronto. Agora escolha o rodapé e a cidade em cada TV, no painel."
