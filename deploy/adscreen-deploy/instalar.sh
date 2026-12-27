#!/usr/bin/env bash
# Instala o deploy automático do AdScreen no servidor (uma vez só).
#   cd ~/ad-screen && git pull && sudo bash deploy/adscreen-deploy/instalar.sh
set -euo pipefail
cd "$(dirname "$0")"
install -m 755 adscreen-deploy.sh /usr/local/bin/adscreen-deploy
install -m 644 adscreen-deploy.service adscreen-deploy.timer /etc/systemd/system/
touch /var/log/adscreen-deploy.log
systemctl daemon-reload
systemctl enable --now adscreen-deploy.timer
echo "Pronto. Próximas conferências:"
systemctl list-timers adscreen-deploy.timer --no-pager
