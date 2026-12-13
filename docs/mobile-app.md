# App móvel do Rider (KIQ-48)

App Flutter (Android e iOS) para o rider: emparelhar uma bicicleta por QR ou código, ver a viagem
ao vivo, terminá-la (ou reportar uma avaria) e ver o CO₂ poupado. Código em
[frontend/mobile](../frontend/mobile); ecrãs feitos a partir das [mockups](mockups/mobile-app/).

| Separador | Ecrã | Mockup |
|---|---|---|
| Ride | Pair a bike → viagem ao vivo → Ride ended | `rider-pair.html`, `rider-ride.html` |
| My trips | Estado vazio ("Coming soon") | — |
| My impact | CO₂ por período, árvores, viagens recentes | `rider-impact.html` |

## Correr

Requisitos: Flutter 3.50+, Android SDK e um emulador (o nosso chama-se `kinetiq`). Para um iPhone real
(precisa de um Mac), ver [mobile-iphone.md](mobile-iphone.md).

```bash
docker compose --profile app up -d --build fleet-management   # na raiz: Postgres, Kafka, Keycloak e a API

sudo modprobe kvm_amd                    # (kvm_intel num Intel) se o /dev/kvm não existir
flutter emulators --launch kinetiq
adb reverse tcp:8081 tcp:8081            # API (Fleet Management)
adb reverse tcp:8180 tcp:8180            # Keycloak
cd frontend/mobile && flutter run
```

O `adb reverse` é preciso porque o Keycloak emite os tokens com issuer `http://localhost:8180/...`: a app
tem de o ver em `localhost`, não em `10.0.2.2`. Repetir os dois `adb reverse` sempre que o emulador
reinicia. A VirtualBox não pode estar carregada ao mesmo tempo que o KVM
(`sudo modprobe -r vboxnetadp vboxnetflt vboxdrv`).

Num **Android real** é igual, com o `adb` ligado ao PC: por cabo USB, ou por Wi-Fi com a "Depuração sem
fios" (Android 11+, `adb pair`). Pelo IP do PC não funciona: o Android só deixa a app usar `http` para
`localhost` e `10.0.2.2`.

Entrar com `rider` / `rider`. Para testar, emparelhar com o código `MB-2026-001` (uma das 5 bicicletas
da BD) em "Enter code manually".

Outros endereços: `flutter run --dart-define=API_BASE_URL=... --dart-define=KEYCLOAK_ISSUER=...
--dart-define=KEYCLOAK_CLIENT_ID=...` (por omissão `http://localhost:8081`,
`http://localhost:8180/realms/kinetiq`, `kinetiq-mobile`).

## Login

Na página do Keycloak (cliente público `kinetiq-mobile`, Authorization Code + PKCE S256, redirect
`pt.ua.kinetiq.rider:/oauthredirect`), como na web. Os tokens ficam no armazenamento seguro do telemóvel
(Keystore no Android, Keychain no iOS) e são renovados 30 s antes de expirarem, e logo ao abrir a app se
já tiverem expirado. Se o Keycloak recusar a renovação (sessão terminada), a app volta ao ecrã de login;
sem rede, aparece "Can't reach KinetiQ…" e a sessão mantém-se.

O cliente está em `infra/keycloak/kinetiq-realm.json`. O realm só é importado se ainda não existir: numa
BD antiga, apagar o realm na consola de admin ou fazer `docker compose down -v`.

## Dados reais e de exemplo

Os ecrãs pedem os dados a interfaces (repositórios). A escolha entre a implementação real (HTTP) e a de
exemplo está toda em [`lib/data_providers.dart`](../frontend/mobile/lib/data_providers.dart). O que vem
de exemplo aparece com o selo **Sample data**.

| Dados | Agora | Quando o backend tiver o endpoint |
|---|---|---|
| Estado da bicicleta | ✅ `GET /bikes/{id}/state` | — |
| Iniciar / terminar viagem | ✅ `POST /bikes/{id}/transitions` (`START_TRIP` / `END_TRIP`) | — |
| Reportar avaria | ✅ `POST /bikes/{id}/breakdown` | — |
| Modelo, hub e bateria ao emparelhar | Exemplo (`SampleBikeDetailsRepository`); `GET /bikes/{id}` é só para staff | Trocar `bikeDetailsRepositoryProvider` |
| Telemetria ao vivo (velocidade, bateria, distância) | Exemplo (`SampleLiveTelemetryRepository`), como nas mockups | Trocar `liveTelemetryRepositoryProvider` (ex.: WebSocket Service) |
| CO₂, distância e viagens recentes | Exemplo (`SampleImpactRepository`); a BD já grava `trips.co2_saved_g` | Trocar `impactRepositoryProvider`; o My trips passa a usar a mesma origem |

## Comportamento a saber

- A viagem em curso fica guardada no telemóvel: se a app fechar, reabre na viagem e o "End ride" funciona.
- Sem resposta da API em 10 s, aparece "Can't reach KinetiQ…" (nunca um spinner infinito).
- Se outro rider ficar com a bicicleta entre a leitura e o "Pair and start ride" (409/403), aparece
  "Bike unavailable".
- Sem telemetria durante 10 s, o chip passa a "⚠ Out of date" e aparece há quanto tempo foi a última.
  Se a telemetria der erro, passa a "✕ Offline" até chegar uma nova leitura.
- Se o `END_TRIP` deixar a bicicleta `IN_MAINTENANCE` (ticket aberto durante a viagem), o ecrã final diz
  que ela vai para manutenção.
- Se a viagem já tinha terminado quando se reporta uma avaria, o ecrã final diz que a avaria não foi
  reportada. O motivo tem no máximo 489 caracteres (o backend guarda `"Breakdown: " + motivo` em 500).
- Durante uma viagem não dá para fazer Sign out ("End your ride before signing out."). Depois do Sign out,
  o resumo da última viagem desaparece.

## Testes

```bash
cd frontend/mobile
flutter analyze
flutter test        # não precisam de emulador, Docker nem Keycloak
```
