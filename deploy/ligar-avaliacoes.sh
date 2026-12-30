#!/usr/bin/env bash
# Liga as avaliações do Google nos anúncios, com a chave da Places API (New).
# Rode no servidor: bash ~/ad-screen/deploy/ligar-avaliacoes.sh
set -euo pipefail
cd "$(dirname "$0")"
umask 077
read -rsp "Cole a chave do Google (ela não aparece na tela): " chave; echo
[[ "$chave" =~ ^[0-9A-Za-z_-]{30,}$ ]] || { echo "essa chave não parece válida; nada foi mudado" >&2; exit 1; }
sed -i '/^GOOGLE_PLACES_API_KEY=/d' .env
echo "GOOGLE_PLACES_API_KEY=$chave" >> .env
docker compose -f docker-compose.prod.yml --env-file .env up -d
echo "Pronto. Agora libere as avaliações do Google na página da organização, em /platform."
