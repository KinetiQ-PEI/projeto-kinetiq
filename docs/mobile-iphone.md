# App do rider num iPhone

Como instalar a [app do rider](mobile-app.md) num iPhone real, com o backend a correr num PC na mesma
rede. Só dá para compilar para iOS num Mac (é uma regra da Apple).

Precisa de:

- um Mac com o Xcode e o Flutter 3.50 ou mais recente;
- um Apple ID (serve uma conta grátis);
- um iPhone com iOS 15 ou mais recente e o cabo;
- o iPhone e o PC do backend na mesma rede. O hotspot do telemóvel funciona; a eduroam pode bloquear
  ligações entre aparelhos.

O backend pode correr no próprio Mac. Nesse caso, onde se lê "PC" usa-se o IP do Mac.

## 1. Backend acessível pela rede (no PC)

O telemóvel não chega ao `localhost` do PC, por isso o Keycloak tem de emitir os tokens com o IP do PC.

1. Descobrir o IP: `hostname -I` (Linux) ou `ipconfig getifaddr en0` (Mac). Exemplo: `192.168.1.50`.
2. No `.env` da raiz do repo:
   ```
   KEYCLOAK_PUBLIC_URL=http://192.168.1.50:8180
   ```
3. Recriar o Keycloak e a API para lerem o novo valor:
   ```bash
   docker compose --profile app up -d keycloak fleet-management
   ```
4. Se o PC tiver firewall, abrir as portas 8081 e 8180 (por exemplo: `sudo ufw allow 8081,8180/tcp`).
5. Confirmar no Safari do iPhone:
   `http://192.168.1.50:8180/realms/kinetiq/.well-known/openid-configuration`. O `issuer` tem de
   mostrar o IP.

Enquanto o IP estiver no `.env`, o emulador Android não consegue fazer login, e a web (`localhost:5173`)
precisa de `VITE_KEYCLOAK_URL` com o mesmo endereço em `frontend/web/.env`. Para voltar ao normal,
apagar a linha (ou pôr `http://localhost:8180`) e repetir o passo 3.

## 2. Preparar o Mac e o iPhone

```bash
git clone <repo> && cd projeto-kinetiq && git checkout <branch do KIQ-48>
cd frontend/mobile && flutter pub get
open ios/Runner.xcworkspace
```

No Xcode:

1. Selecionar o target **Runner** e abrir **Signing & Capabilities**.
2. Em **Team**, escolher o Apple ID (se não aparecer: "Add an Account…").
3. Se o Xcode disser que o bundle id `pt.ua.kinetiq.rider` já está a ser usado, acrescentar um sufixo
   (por exemplo `pt.ua.kinetiq.rider.ana`). O login não depende do bundle id. Não fazer commit desta
   mudança.

No iPhone, ligado por cabo: aceitar "Confiar neste computador". Ativar também
Definições → Privacidade e segurança → Modo de programador (iOS 16 ou mais recente; o iPhone reinicia).

## 3. Instalar

Com o iPhone ligado (`flutter devices` mostra o id):

```bash
flutter run --release -d <id do iPhone> \
  --dart-define=API_BASE_URL=http://192.168.1.50:8081 \
  --dart-define=KEYCLOAK_ISSUER=http://192.168.1.50:8180/realms/kinetiq
```

- O `--release` deixa abrir a app no ecrã inicial sem o Mac ligado. Uma build de debug no iPhone só
  abre a partir do `flutter run` ou do Xcode.
- Na primeira vez, o iOS bloqueia a app. Ir a Definições → Geral → VPN e gestão de dispositivos, tocar
  no Apple ID e escolher "Confiar".
- Com um Apple ID grátis, a app deixa de abrir ao fim de 7 dias. Para continuar, basta repetir o
  `flutter run`.

## 4. Testar

No primeiro "Sign in", o iOS pede acesso à **rede local** (para chegar ao PC); ao ler um QR, pede a
**câmara**. É preciso aceitar os dois. Essa primeira tentativa de login costuma falhar enquanto o pedido
está aberto: depois de aceitar, tocar outra vez em "Sign in". O iOS pergunta então se a app pode usar o
endereço do PC para iniciar sessão: escolher "Continuar".

Entrar com `rider` / `rider` e emparelhar com o código `MB-2026-001`, como no
[guia da app](mobile-app.md).

## Se algo falhar

| Sintoma | Causa provável |
|---|---|
| A página de login não abre ou aparece "Can't reach KinetiQ…" | Redes diferentes, firewall do PC, ou o acesso à rede local foi recusado (Definições → KinetiQ Rider → Rede local). |
| O login funciona, mas a app volta ao ecrã de login | O `KEYCLOAK_ISSUER` do `flutter run` não é igual ao `KEYCLOAK_PUBLIC_URL` + `/realms/kinetiq`, ou faltou recriar o Keycloak e a API (passo 3 do ponto 1). |
| A app não abre no ecrã inicial | Passaram os 7 dias do Apple ID grátis, ou é uma build de debug. |
| A página do Keycloak diz "HTTPS required" | O iPhone chega ao PC com um IP público (acontece em algumas redes), e o realm só aceita `http` de IPs privados. Usar o hotspot do telemóvel ou uma rede de casa. |

## Quando houver uma VM com HTTPS

O código da app não muda. Muda o seguinte:

- `KEYCLOAK_PUBLIC_URL=https://<endereço da VM>` no `.env` da VM;
- os `--dart-define` com os endereços `https://` da VM;
- sai o bloco `NSAppTransportSecurity` de `frontend/mobile/ios/Runner/Info.plist`, porque só existe
  para permitir `http`.

O resto (reverse proxy com HTTPS, Keycloak em modo `start`, redirects da web no realm) faz parte do
deploy na VM.
