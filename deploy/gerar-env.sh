#!/usr/bin/env bash
# Cria deploy/.env com segredos aleatórios (não sobrescreve se já existir).
set -euo pipefail
cd "$(dirname "$0")"
s() { openssl rand -hex 24; }
if [ -f .env ]; then echo "deploy/.env já existe; nada mudou"; exit 0; fi
umask 077
printf 'POSTGRES_PASSWORD=%s\nJWT_SECRET=%s\nADMIN_PASSWORD=%s\n' "$(s)" "$(s)" "$(openssl rand -hex 10)" > .env
echo "criado deploy/.env"
