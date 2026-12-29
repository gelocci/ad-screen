#!/usr/bin/env bash
# Liga o trânsito por região nos anúncios, com a chave da TomTom (Routing API e Geocoding API).
# Rode no servidor: bash ~/ad-screen/deploy/ligar-transito.sh
set -euo pipefail
cd "$(dirname "$0")"
umask 077
read -rsp "Cole a chave da TomTom (ela não aparece na tela): " chave; echo
[[ "$chave" =~ ^[0-9A-Za-z_-]{20,}$ ]] || { echo "essa chave não parece válida; nada foi mudado" >&2; exit 1; }
sed -i '/^TOMTOM_API_KEY=/d' .env
echo "TOMTOM_API_KEY=$chave" >> .env
docker compose -f docker-compose.prod.yml --env-file .env up -d
echo "Pronto. Agora libere o trânsito na página da organização, em /platform, e preencha o endereço de cada TV."
