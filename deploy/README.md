# Deploy no servidor gelocci-01

O AdScreen roda em Docker, ao lado da Carteira e da Metas, atrás do mesmo Caddy e do mesmo Keycloak
(repo [gelocci/authenticator](https://github.com/gelocci/authenticator), em `~/authenticator`).

```
docker-compose.prod.yml   app (127.0.0.1:3300) + Postgres próprio
primeira-vez.sh           faz a instalação inteira
ligar-clima.sh            põe a chave do OpenWeather no .env, para a temperatura no rodapé das TVs
ligar-avaliacoes.sh       põe a chave do Google no .env, para as avaliações nos anúncios
ligar-transito.sh         põe a chave da TomTom no .env, para o trânsito por região
ligar-login.sh            login pelo Keycloak, em um realm só do AdScreen, e os e-mails
ligar-email.sh            só os e-mails, com a conta que o Keycloak já usa
ligar-enderecos.sh        cada organização no próprio endereço (<nome>.adscreen.gelocci.com.br)
gerar-env.sh              cria deploy/.env com segredos aleatórios e o e-mail de quem administra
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
   Ele pergunta o e-mail de quem vai administrar o AdScreen.
   O script gera os segredos, sobe o app e o banco, publica o endereço no Caddy (conferindo a configuração antes de
   reiniciar), liga o deploy automático e, por fim, o login e os e-mails (`ligar-login.sh`). Pode ser rodado de novo.
3. **Criar a conta** com esse e-mail em https://adscreen.gelocci.com.br/login.

Para trocar ou somar administradores: `PLATFORM_ADMINS` em `deploy/.env` (e-mails separados por
vírgula) e `docker compose -f deploy/docker-compose.prod.yml --env-file deploy/.env up -d`.

O login liga com `bash ~/ad-screen/deploy/ligar-login.sh`, que também liga os e-mails. As contas ficam no Keycloak do
gelocci/authenticator, em um realm só do AdScreen (`adscreen`, client `gelocci-adscreen`): as do Metas e da Carteira não valem aqui, nem o contrário.
Quem já tinha conta cria a de lá com o mesmo e-mail e continua com as suas organizações. A mesma conta pode administrar
o AdScreen e ter organizações: ao entrar, ela escolhe. Para voltar ao login por senha, `LOGIN_CENTRAL=false` no `.env` e o `up -d` acima.
Com ele desligado, quem administra entra com `admin@gelocci.com.br` (ou o `ADMIN_EMAIL` do `.env`) e a senha de `ADMIN_PASSWORD` do `.env` (de 8 a 72 caracteres, entre aspas simples se tiver `$` ou `#`). Mudou a senha, rode o
mesmo `up -d` acima.

A temperatura no rodapé das TVs usa a mesma conta do OpenWeather do Digest: rode
`bash ~/ad-screen/deploy/ligar-clima.sh` uma vez. Sem a chave, o rodapé mostra só hora e dia.

O trânsito por região usa a TomTom (chave com Routing API e Geocoding API): rode `bash ~/ad-screen/deploy/ligar-transito.sh`
uma vez. Depois, libere o serviço na página de cada organização, em /platform.

As avaliações do Google usam a Places API (New), paga depois da cota grátis do mês: rode `bash ~/ad-screen/deploy/ligar-avaliacoes.sh`
uma vez. No Google, restrinja a chave a essa API e ponha um limite de consultas por dia. Depois, libere o serviço na página de cada organização, em /platform.

## Um endereço por organização

Uma vez só: na Cloudflare, registro `*.adscreen` com o mesmo IP do `adscreen` e o **proxy desligado** (o certificado
grátis da Cloudflare não cobre esse segundo nível; quem tira o certificado é o Caddy). Depois, no servidor:
`bash ~/ad-screen/deploy/ligar-enderecos.sh`. Organização nova já nasce com o endereço funcionando.

Para desligar: apague `ORGANIZATION_DOMAIN` de `deploy/.env` e rode o `up -d` acima; o painel volta para `/admin`.

## Convite de usuário por e-mail

Sem configurar nada, o painel mostra o link do convite para copiar ou mandar pelo WhatsApp. Para o AdScreen mandar
sozinho, com a conta de e-mail que o Keycloak já usa no realm `gelocci`, rode uma vez `bash ~/ad-screen/deploy/ligar-email.sh`. O convite
sai de `adscreen@` no mesmo domínio (se a conta não for do Resend, do remetente que está lá).

Com outro serviço, preencha em `deploy/.env` os dados dele (SMTP com STARTTLS) e rode o `up -d` acima: `MAIL_HOST`,
`MAIL_PORT` (587 se faltar), `MAIL_USER`, `MAIL_PASSWORD` e `MAIL_FROM` (o endereço que aparece como remetente). Para
desligar, deixe `MAIL_HOST` em branco.

## Endereços

| | |
|---|---|
| `/` | apresentação (`frontend/landing/index.html`, copiada no build) |
| `/register` | a empresa se cadastra: conta, nome e pontos |
| `/login`, `/logout` | entrar e sair, pelo Gelocci Auth |
| `/activate` | a TV abre este e mostra o QR code; o celular cai em `/pair` |
| `/tv` | a TV passando os anúncios |
| `/contact` | fale conosco; as mensagens chegam em `/platform/messages` |
| `/invite` | link em que o dono cria a senha, só quando o login central está desligado |
| `<organização>.adscreen.gelocci.com.br` | painel de cada organização, com `/users`, `/screens`, `/ads`... |
| `/admin` | leva ao endereço da organização; é o próprio painel enquanto `ORGANIZATION_DOMAIN` está vazio |
| `/platform`, `/platform/login` | painel de quem administra o AdScreen |
| `/platform/audit` | auditoria: quem fez o quê e quando |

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
