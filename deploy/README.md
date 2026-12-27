# Deploy no servidor gelocci-01

O AdScreen roda em Docker, ao lado da Carteira e da Metas, atrás do mesmo Caddy
(repo [gelocci/authenticator](https://github.com/gelocci/authenticator), em `~/authenticator`).

```
docker-compose.prod.yml   app (127.0.0.1:3300) + Postgres próprio
primeira-vez.sh           faz a instalação inteira
gerar-env.sh              cria deploy/.env com segredos aleatórios
caddy/adscreen.caddy      bloco do Caddy para adscreen.gelocci.com.br
adscreen-deploy/          deploy automático a partir do branch "producao"
```

## Primeira vez

1. **DNS na Cloudflare:** registro `adscreen` igual ao `metas` (mesmo IP e mesmo status de proxy).
2. **No servidor, como `gerson`:**
   ```bash
   git clone https://github.com/gelocci/ad-screen.git ~/ad-screen
   bash ~/ad-screen/deploy/primeira-vez.sh
   ```
   O script gera os segredos, sobe o app e o banco, publica o endereço no Caddy (conferindo a
   configuração antes de reiniciar) e liga o deploy automático. Pode ser rodado de novo.
3. **Entrar** em https://adscreen.gelocci.com.br com `admin@locci.com.br` e a senha de `ADMIN_PASSWORD`:
   `grep ADMIN_PASSWORD ~/ad-screen/deploy/.env`. Mudar esse valor depois não troca a senha da conta.

## Dia a dia

Depois do merge na `main`, o pipeline testa e move o branch `producao`. O servidor confere a cada
2 minutos, faz backup do banco, sobe a versão nova e volta para a anterior se ela não responder.

- Acompanhar: `journalctl -u adscreen-deploy -f` ou `tail -f /var/log/adscreen-deploy.log`.
- Versão no ar: `curl -s http://127.0.0.1:3300/actuator/info`.
- Logs do app: `docker compose -f ~/ad-screen/deploy/docker-compose.prod.yml --env-file ~/ad-screen/deploy/.env logs -f app`.
- Pausar: `sudo systemctl stop adscreen-deploy.timer` (voltar: `start`).
- Se algo em `adscreen-deploy/` mudar: `cd ~/ad-screen && git pull && sudo bash deploy/adscreen-deploy/instalar.sh`.
- Se `caddy/adscreen.caddy` mudar: rode o `primeira-vez.sh` de novo.

O backup diário do servidor acha o banco do AdScreen sozinho.

Regra para o código: migrações só acrescentam (nada de apagar ou renomear coluna), para a versão
anterior continuar funcionando se o deploy voltar atrás.
