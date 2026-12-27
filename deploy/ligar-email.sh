#!/usr/bin/env bash
# Liga o envio dos convites por e-mail, com a mesma conta do Resend que o Digest usa.
# Rode no servidor: bash ~/ad-screen/deploy/ligar-email.sh
set -euo pipefail
cd "$(dirname "$0")"
umask 077
DIGEST_ENV="${DIGEST_ENV:-/etc/digest/digest.env}"
HOST="${MAIL_HOST:-smtp.resend.com}"
[ -f .env ] || { echo "não achei deploy/.env; rode antes o primeira-vez.sh" >&2; exit 1; }
do_digest() {
  if sudo test -f "$DIGEST_ENV"; then sudo sed -n "s/^$1=//p" "$DIGEST_ENV" | tail -1 | tr -d "\"' \r"; fi
}

chave=$(do_digest RESEND_API_KEY)
if [ -z "$chave" ]; then
  echo "não achei a chave em $DIGEST_ENV"
  read -rsp "Cole a RESEND_API_KEY do Digest: " chave; echo
fi
[[ "$chave" =~ ^re_[0-9A-Za-z_]+$ ]] || { echo "essa chave não parece do Resend; nada foi mudado" >&2; exit 1; }

# o Resend só manda por um domínio confirmado lá: vale o mesmo do Digest
remetente=$(do_digest FROM_EMAIL)
dominio="${remetente##*@}"
dominio="${dominio%>}"
dominio="${dominio:-gelocci.com.br}"
if [[ ! "$dominio" =~ ^[0-9A-Za-z.-]+$ ]] || [ "$dominio" = resend.dev ]; then
  echo "o remetente do Digest ($dominio) não serve para mandar convites; nada foi mudado" >&2
  exit 1
fi

# entra no Resend sem mandar nada; a chave vai pela entrada, para não aparecer na lista de processos
porta=
for p in 587 2587; do # há servidores em que a 587 é bloqueada
  codigo=0
  printf 'user = "resend:%s"\n' "$chave" |
    curl -sS -m 20 --ssl-reqd -o /dev/null -K - -X NOOP "smtp://$HOST:$p" 2>/dev/null || codigo=$?
  [ "$codigo" != 67 ] || { echo "o Resend recusou a chave; nada foi mudado" >&2; exit 1; }
  if [ "$codigo" = 0 ]; then porta=$p; break; fi
done
[ -n "$porta" ] || { echo "não consegui falar com $HOST (erro $codigo); nada foi mudado" >&2; exit 1; }

sed -i '/^MAIL_\(HOST\|PORT\|USER\|PASSWORD\|FROM\)=/d' .env
cat >> .env <<FIM
MAIL_HOST=$HOST
MAIL_PORT=$porta
MAIL_USER=resend
MAIL_PASSWORD=$chave
MAIL_FROM=adscreen@$dominio
FIM
# sem a versão, o deploy automático acharia que falta instalar e subiria tudo de novo
APP_VERSAO="$(git rev-parse --short HEAD) de $(date -d @"$(git log -1 --format=%ct)" '+%d/%m %H:%M')"
export APP_VERSAO
docker compose -f docker-compose.prod.yml --env-file .env up -d
echo "Pronto. Os convites saem de adscreen@$dominio. Para testar, convide alguém em Usuários."
