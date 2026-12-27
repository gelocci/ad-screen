#!/usr/bin/env bash
# Liga os e-mails do AdScreen com a mesma conta que o Keycloak já usa para o Metas e a Carteira
# (painel do Keycloak > realm gelocci > Realm settings > Email).
# Rode no servidor: bash ~/ad-screen/deploy/ligar-email.sh
set -euo pipefail
cd "$(dirname "$0")"
umask 077
AUTH="${AUTH_DIR:-$HOME/authenticator}"
[ -f .env ] || { echo "não achei deploy/.env; rode antes o primeira-vez.sh" >&2; exit 1; }

# direto do banco do Keycloak, porque o painel e a API não mostram a senha
config=$(cd "$AUTH" && docker compose exec -T kc-postgres psql -U keycloak -d keycloak -Atq -c \
  "select c.name || '=' || c.value from realm_smtp_config c join realm r on r.id = c.realm_id where r.name = 'gelocci'" </dev/null)
do_keycloak() { sed -n "s/^$1=//p" <<<"$config"; }
HOST=$(do_keycloak host) USUARIO=$(do_keycloak user) SENHA=$(do_keycloak password) REMETENTE=$(do_keycloak from)
if [ -z "$HOST" ] || [ -z "$USUARIO" ] || [ -z "$SENHA" ] || [ -z "$REMETENTE" ]; then
  echo "o realm gelocci não tem servidor, usuário, senha e remetente de e-mail no Keycloak; nada foi mudado" >&2
  exit 1
fi
for v in "$HOST" "$USUARIO" "$SENHA" "$REMETENTE"; do
  [[ "$v" =~ ^[0-9A-Za-z@._+-]+$ ]] || { echo "a configuração de e-mail do Keycloak tem um caractere que este script não aceita; nada foi mudado" >&2; exit 1; }
done
# o Resend aceita qualquer nome no domínio confirmado; em outros serviços vale o remetente que já está lá
[ "$HOST" != smtp.resend.com ] || REMETENTE="adscreen@${REMETENTE##*@}"

# entra na conta sem mandar nada; a senha vai pela entrada, para não aparecer na lista de processos
porta=
for p in 587 2587; do # há servidores em que a 587 é bloqueada, e o Resend atende também na 2587
  codigo=0
  printf 'user = "%s:%s"\n' "$USUARIO" "$SENHA" |
    curl -sS -m 20 --ssl-reqd -o /dev/null -K - -X NOOP "smtp://$HOST:$p" 2>/dev/null || codigo=$?
  [ "$codigo" != 67 ] || { echo "$HOST recusou o usuário ou a senha; nada foi mudado" >&2; exit 1; }
  if [ "$codigo" = 0 ]; then porta=$p; break; fi
done
[ -n "$porta" ] || { echo "não consegui falar com $HOST (erro $codigo); nada foi mudado" >&2; exit 1; }

sed -i '/^MAIL_\(HOST\|PORT\|USER\|PASSWORD\|FROM\)=/d' .env
cat >> .env <<FIM
MAIL_HOST=$HOST
MAIL_PORT=$porta
MAIL_USER=$USUARIO
MAIL_PASSWORD=$SENHA
MAIL_FROM=$REMETENTE
FIM
# sem a versão, o deploy automático acharia que falta instalar e subiria tudo de novo
APP_VERSAO="$(git rev-parse --short HEAD) de $(date -d @"$(git log -1 --format=%ct)" '+%d/%m %H:%M')"
export APP_VERSAO
docker compose -f docker-compose.prod.yml --env-file .env up -d
echo "Pronto. Os convites saem de $REMETENTE. Para testar, convide alguém em Usuários."
