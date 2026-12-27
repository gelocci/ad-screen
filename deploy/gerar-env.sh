#!/usr/bin/env bash
# Cria deploy/.env com segredos aleatórios, ou completa o que faltar num .env que já existe.
#   PLATFORM_ADMINS=voce@empresa.com bash deploy/gerar-env.sh
set -euo pipefail
cd "$(dirname "$0")"
umask 077
touch .env
falta() { ! grep -q "^$1=." .env; }
grava() { sed -i "/^$1=/d" .env; printf '%s=%s\n' "$1" "$2" >> .env; }
s() { openssl rand -hex 24; }

if falta POSTGRES_PASSWORD; then grava POSTGRES_PASSWORD "$(s)"; fi
if falta JWT_SECRET; then grava JWT_SECRET "$(s)"; fi
if falta PLATFORM_ADMINS; then
  : "${PLATFORM_ADMINS:=}"
  [ -n "$PLATFORM_ADMINS" ] || read -rp "E-mail da sua conta gelocci (vai administrar o AdScreen): " PLATFORM_ADMINS
  [ -n "$PLATFORM_ADMINS" ] || { echo "sem e-mail não dá para continuar" >&2; exit 1; }
  grava PLATFORM_ADMINS "$PLATFORM_ADMINS"
fi
echo "deploy/.env pronto"
