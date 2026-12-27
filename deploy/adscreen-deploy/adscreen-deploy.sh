#!/usr/bin/env bash
# Deploy automático do AdScreen (roda como root pelo adscreen-deploy.timer, a cada 2 minutos).
#
# Se o branch "producao" do GitHub tem commit novo (o CI só move esse branch depois que
# os testes com banco e a imagem passaram na main):
#   1. backup do banco (local + Cloudflare R2, se o rclone estiver configurado);
#   2. atualiza o código (git, como o usuário dono do repositório);
#   3. reconstrói e sobe (as migrações rodam sozinhas na subida);
#   4. confere /actuator/health; se não responder, volta para o commit anterior.
# Log: journalctl -u adscreen-deploy   (e /var/log/adscreen-deploy.log)
set -euo pipefail

REPO="${ADSCREEN_REPO:-/home/gerson/ad-screen}"
DONO="${ADSCREEN_DONO:-gerson}"
BRANCH="${ADSCREEN_BRANCH:-producao}"
BUCKET="${BACKUP_BUCKET:-gelocci-backups}"
LOG=/var/log/adscreen-deploy.log
TRAVA=/run/adscreen-deploy.lock
COMPOSE=(docker compose -f "$REPO/deploy/docker-compose.prod.yml" --env-file "$REPO/deploy/.env")

exec 9>"$TRAVA"
flock -n 9 || exit 0

log() { echo "$(date '+%F %T') $*" | tee -a "$LOG"; }
git_() { sudo -u "$DONO" git -C "$REPO" "$@"; }

git_ ls-remote --exit-code --heads origin "$BRANCH" >/dev/null 2>&1 || exit 0
git_ fetch -q origin "$BRANCH"
atual=$(git_ rev-parse HEAD)
novo=$(git_ rev-parse "origin/$BRANCH")
# em dia só se o código E o container que responde no /actuator/info estão na versão do branch
# (um git pull feito à mão deixa o código novo com a imagem velha rodando)
no_ar=$(curl -fsS -m 5 http://127.0.0.1:3300/actuator/info 2>/dev/null | sed -n 's/.*"versao":"\([0-9a-f]*\).*/\1/p' || true)
[ "$atual" = "$novo" ] && [ -n "$no_ar" ] && [ "${novo#"$no_ar"}" != "$novo" ] && exit 0
[ "$(git_ rev-parse -q --verify refs/adscreen/falhou || true)" = "$novo" ] && exit 0
trap 'log "ERRO inesperado na linha $LINENO (deploy de ${novo:0:7} interrompido)"' ERR

[ "$atual" = "$novo" ] && atual=$(git_ rev-parse "$novo~1")   # código já puxado: volta para o anterior em caso de erro
log "versão nova em $BRANCH: ${atual:0:7} -> ${novo:0:7} ($(git_ log -1 --format=%s "origin/$BRANCH"))"

# 1. backup antes de qualquer migração
DIR=/var/backups/postgres
mkdir -p "$DIR"
arq="$DIR/adscreen-predeploy_$(date +%Y-%m-%d_%H%M)_${novo:0:7}.sql.gz"
if docker ps --format '{{.Names}}' | grep -x adscreen-postgres-1 >/dev/null; then
  docker exec adscreen-postgres-1 pg_dumpall -U adscreen | gzip -9 > "$arq"
  log "backup $(du -h "$arq" | cut -f1) em $arq"
  if command -v rclone >/dev/null; then
    rclone copy "$arq" "r2:${BUCKET}/$(hostname)/postgres" >/dev/null 2>&1 || log "aviso: backup não subiu para o R2 (ficou só local)"
  fi
fi

subir() {
  export APP_VERSAO="$(git_ rev-parse --short HEAD) de $(date -d @"$(git_ log -1 --format=%ct)" '+%d/%m %H:%M')"
  "${COMPOSE[@]}" up -d --build >>"$LOG" 2>&1
}

saudavel() {
  for _ in $(seq 1 60); do
    curl -fsS http://127.0.0.1:3300/actuator/health 2>/dev/null | grep '"status":"UP"' >/dev/null && return 0
    sleep 3
  done
  return 1
}

git_ reset -q --hard "$novo"
if subir && saudavel; then
  log "ok: no ar a versão ${novo:0:7}"
  docker image prune -f >/dev/null 2>&1 || true
  exit 0
fi

log "ERRO: a versão ${novo:0:7} não subiu; voltando para ${atual:0:7}"
git_ reset -q --hard "$atual"
if subir && saudavel; then
  log "voltou para ${atual:0:7}. Se a nova versão tinha migração, o banco anterior está em $arq"
else
  log "ERRO GRAVE: nem a versão anterior subiu. Veja: ${COMPOSE[*]} logs app"
fi
git_ update-ref refs/adscreen/falhou "$novo"
exit 1
