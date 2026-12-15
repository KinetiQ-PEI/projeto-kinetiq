# projeto-kinetiq
KinetiQ PEI 2026/2027

O **KinetiQ** serve para gerir uma frota de bicicletas partilhadas. Quem gere a frota vê onde está cada
bicicleta, em que estado está e quais precisam de atenção. Quem pedala pega numa bicicleta livre com o
telemóvel. O caso principal é uma empresa com um campus, e uma família com algumas bicicletas é a versão
pequena do mesmo problema.

**[Visão geral do projeto →](docs/overview.md)** (problema, quem usa, um dia na frota e o porquê da arquitetura)

## Demo MS4: do simulador à dashboard

```
simulador ─MQTT─▶ Mosquitto ─▶ Kafka (raw) ─▶ Telemetry Processing ─▶ Kafka (processed) ─┬─▶ InfluxDB (histórico)
                                                                                         └─▶ Fleet Management ─▶ PostgreSQL
                                                         dashboard web ─▶ API Gateway ─▶ Fleet Management
```

Cenário: as bicicletas do simulador movem-se, uma entra na `CONSTRUCTION_SITE` e gera um alerta
`UNAUTHORIZED_ZONE`, o operador abre um ticket (a bicicleta vai para `IN_MAINTENANCE`) e o técnico
resolve-o (volta a `AVAILABLE`). Com as imagens já construídas, corre do zero em ~5 minutos.

**Antes da apresentação (uma vez, demora):** construir as imagens e instalar a dashboard, para a demo não
depender da rede.

```bash
docker compose --profile app --profile simulation build
(cd frontend/web && npm ci)
```

**0. Arrancar do zero** (terminal 1, ~2 min)

```bash
docker compose --profile app --profile simulation down -v
docker compose --profile app up -d --wait \
  influxdb kafka-connect-init telemetry-processing fleet-management api-gateway kafka-ui
```

O comando só termina quando está tudo pronto. Ver: `docker compose ps -a` com os serviços `healthy` e
`mosquitto-certs`, `kafka-init` e `kafka-connect-init` em `Exited (0)`. Se o `kafka-connect-init` falhar,
voltar a correr `docker compose up kafka-connect-init`.

**1. Dashboard** (terminal 2)

```bash
cd frontend/web
VITE_REAL_API=overview,bikes,maintenance,alerts npm run dev
```

Abrir http://localhost:5173 e entrar como `operator` / `operator`. Ver: Overview com as 5 bicicletas
(`MB-2026-001` a `005`) em `Available` e sem alertas.

**2. Bicicletas a mover-se** (terminal 1)

```bash
SIM_SEED=164 docker compose up -d simulator
```

Ver: **Live map** com as 5 bicicletas a andar no circuito (atualiza de 5 em 5 s) e a zona proibida
*Construction site* a vermelho; em **Bikes**, bateria, zona e posição de cada uma. Com `SIM_SEED=164`, a
`MB-2026-001` entra na zona proibida ~1 min depois; a seguinte só ~4 min mais tarde.

**3. Alerta** (~1 min depois de arrancar o simulador)

Ver: a `MB-2026-001` entra na *Construction site* e aparece no **Overview → Open alerts** um alerta
`UNAUTHORIZED_ZONE`, "Entered restricted zone (CONSTRUCTION_SITE)". O Overview atualiza de 30 em 30 s
(ou recarregar a página).

**4. Operador cria o ticket**

No alerta: clicar no título → **Create maintenance ticket** → **Create ticket**. Ver: o alerta passa a
"Ticket open"; em **Bikes → MB-2026-001**, estado `In maintenance` e, no histórico,
`AVAILABLE → IN_MAINTENANCE` (`SEND_TO_MAINTENANCE`, Fleet operator); em **Maintenance**, o ticket `OPEN`.

**5. Técnico resolve**

Menu do utilizador → **Sign out** e entrar como `technician` / `technician`. Em **Maintenance**, no ticket:
**Claim** → **Resolve** → *Repaired* → **Resolve as Repaired**. Ver: ticket `RESOLVED`; em
**Bikes → MB-2026-001**, estado `Available` e, no histórico, `IN_MAINTENANCE → AVAILABLE`
(`COMPLETE_REPAIR`, Technician); o alerta sai do Overview.

**Fim:** `docker compose stop simulator` (ou `--profile app --profile simulation down -v` para apagar tudo).

Notas para a apresentação:

- A telemetria do simulador diz `IN_USE`, mas o estado da bicicleta só muda pelo ciclo de vida (app,
  dashboard, tickets). Por isso as bicicletas andam no mapa em `Available`, e a `MB-2026-001` continua a
  andar depois de ir para manutenção: o simulador não sabe do ticket.
- Kafka UI em http://localhost:8089 (tópicos `telemetry.device.processed` e
  `fleet.alerts`), logs com `docker compose logs -f fleet-management`.
- Plano B: o vídeo da demo está na pasta partilhada da equipa.

**Ensaio automático (sem browser).** O [tools/demo_e2e.py](tools/demo_e2e.py) faz pela API Gateway o que na
demo se faz na dashboard: confirma que as bicicletas se mexem, espera pelo alerta, abre o ticket como
`operator` e resolve-o como `technician`. Não precisa da dashboard (passo 1), só do stack e do simulador.
Termina com código 0 se tudo passar. Como abre e resolve um ticket, no fim volta-se ao zero com `down -v`.

```bash
docker compose --profile app --profile simulation down -v
docker compose --profile app up -d --wait \
  influxdb kafka-connect-init telemetry-processing fleet-management api-gateway kafka-ui
SIM_SEED=164 docker compose up -d simulator
python3 tools/demo_e2e.py        # ~1-2 min; só biblioteca padrão; --help para outros endereços e timeouts
docker compose --profile app --profile simulation down -v
```

## Ambiente base (Docker Compose)

Infraestrutura partilhada pelos serviços Spring Boot. Requisitos: Docker + Docker Compose v2.

```bash
docker compose up -d --build   # arrancar tudo (o 1.º arranque faz build do Kafka Connect)
docker compose ps -a           # estado dos serviços (esperar por "healthy"; os *-init/-certs terminam com Exited (0))
docker compose logs -f kafka
docker compose down            # parar (adicionar -v para apagar todos os dados)
```

Credenciais por omissão em [.env.example](.env.example). Para alterar, copiar para `.env`.

| Serviço       | Host (o teu PC)                 | Dentro do compose     | Para quê                                   |
|---------------|---------------------------------|-----------------------|--------------------------------------------|
| Mosquitto     | `localhost:1883` / `:8883` (TLS) / `:9001` (WS) | `mosquitto:1883` | ESP32 e simuladores publicam aqui |
| Kafka         | `localhost:9092`                | `kafka:29092`         | event bus                                  |
| Kafka Connect | http://localhost:8083           | `kafka-connect:8083`  | MQTT Source, JDBC Sink, InfluxDB Sink      |
| Kafka UI      | http://localhost:8089           | –                     | ver tópicos, mensagens e connectors        |
| InfluxDB 2.7  | http://localhost:8086           | `influxdb:8086`       | histórico de telemetria (bucket `telemetry`) |
| PostgreSQL 17 + PostGIS | `localhost:5432`      | `postgres:5432`       | dados operacionais (BD `kinetiq`)          |
| Keycloak 26   | http://localhost:8180           | `keycloak:8080`       | autenticação (admin / admin)               |

Serviços da aplicação (perfil `app`: `docker compose --profile app up -d --build`):

| Serviço          | Host (o teu PC)       | Dentro do compose         | Para quê                                              |
|------------------|-----------------------|---------------------------|-------------------------------------------------------|
| API Gateway      | http://localhost:8080 | `api-gateway:8080`        | entrada única dos clientes: `/api/**` → serviços ([README](backend/api-gateway/README.md)) |
| Fleet Management | http://localhost:8081 | `fleet-management:8081`   | estado da frota, viagens, manutenção ([README](backend/fleet-management/README.md)) |

Os clientes (dashboard, app) chamam sempre a API Gateway, em `/api/...`.
A porta 8080 do host fica livre para o API Gateway. O Telemetry Processing usa a porta 8080
apenas dentro do contentor para `/actuator/health`; o Fleet Management responde em
`http://localhost:8081/actuator/health`. Ambos têm healthcheck no perfil `app`.

Serviços que correm uma vez e terminam:

| Serviço              | O que faz                                                                 |
|----------------------|---------------------------------------------------------------------------|
| `mosquitto-certs`    | gera a CA e o certificado TLS do Mosquitto em `infra/mosquitto/certs/`    |
| `kafka-init`         | cria os tópicos Kafka                                                     |
| `kafka-connect-init` | regista/atualiza os connectors de `infra/kafka-connect/connectors/`       |

### Simulador IoT (KIQ-36)

```bash
docker compose up -d --build simulator
docker compose logs -f simulator
docker compose exec mosquitto mosquitto_sub -t 'kinetiq/bikes/+/telemetry' -v
docker compose stop simulator
```

O serviço simula cinco bicicletas em simultâneo e publica telemetria a cada dois
segundos, conforme o [schema do projeto](docs/schemas/telemetry-schema.json).
Está no perfil `simulation`: arranca quando indicado explicitamente ou com
`docker compose --profile simulation up -d --build` (infraestrutura completa).

O simulador aguarda pelo estado saudável do Mosquitto e, por omissão, liga-se a
`mosquitto:1883`. `MQTT_HOST` e `MQTT_PORT` permitem escolher outro broker MQTT TCP.
Em Docker, `localhost` refere-se ao próprio contentor; para um broker no host com
Docker Desktop, usar `host.docker.internal`.
Publica com QoS 1 nos tópicos `kinetiq/bikes/<bikeId>/telemetry`; cada evento tem
UUID próprio e timestamp Unix em milissegundos. Os trajetos são fictícios, na zona
de Aveiro, com velocidade em km/h, odómetro em km e bateria em percentagem inteira.
O odómetro e a bateria reiniciam em cada execução.

Este contrato mantém o schema e os tópicos existentes do projeto, conforme a
decisão de integração da KIQ-36; substitui o formato plano e o timestamp ISO-8601
do enunciado inicial.

Configurar no `.env` da raiz ou nas variáveis de ambiente; exemplos em
[.env.example](.env.example). Depois de alterar, executar `docker compose up -d simulator`.

| Variável | Valor por omissão | Função |
|----------|-------------------|--------|
| `MQTT_HOST` | `mosquitto` no Compose; `localhost` em Python local | Endereço do broker |
| `MQTT_PORT` | `1883` | Porta MQTT TCP, sem TLS |
| `SIM_BIKE_COUNT` | `5` | Número de bicicletas (5–999) |
| `SIM_INTERVAL_SECONDS` | `2` | Intervalo entre mensagens de cada bicicleta |
| `SIM_BIKE_YEAR` | `2026` no Compose; ano UTC atual em Python local | Ano dos IDs `MB-AAAA-NNN`. Tem de bater com as bicicletas registadas na BD |
| `SIM_SEED` | Aleatória | Semente opcional para reproduzir os movimentos |
| `MQTT_TIMEOUT_SECONDS` | `10` | Limite de espera de ligação ou confirmação |
| `MQTT_TOPIC_TEMPLATE` | `kinetiq/bikes/{bike_id}/telemetry` | Tópico; deve conter `{bike_id}` uma vez |
| `MQTT_USERNAME` / `MQTT_PASSWORD` | Sem valores | Autenticação opcional |

Manter o tópico por omissão para corresponder à subscrição do conector Kafka.
As variáveis configuram o destino do simulador; não alteram o listener do Mosquitto
nem o destino do conector Kafka. O Compose mantém a dependência do Mosquitto local,
mesmo quando se escolhe um broker externo.

Os parâmetros físicos, precisões, limites e temporizações internas estão definidos
como constantes em `simulator/telemetry.py` e `simulator/publisher.py`. A dependência
MQTT está fixada em `requirements.txt` e a imagem Python está fixada por digest no
Dockerfile; atualizar estas referências explicitamente ao atualizar versões.

O cliente tenta reconectar após perda da ligação. Se a ligação ou uma confirmação
não chegar dentro de `MQTT_TIMEOUT_SECONDS`, termina com erro e o Compose reinicia-o.
QoS 1 pode entregar duplicados; usar `eventId` para os identificar.

Para uma execução finita, com três mensagens por bicicleta:

```bash
docker compose run --rm simulator --messages-per-bike 3
```

### Ingestion Pipeline

```
ESP32 / simulador ──MQTT──▶ Mosquitto ──MQTT Source connector──▶ Kafka: telemetry.device.raw
                                                                       │
                                     Telemetry Processing Service ◀────┘
                                       ├──▶ telemetry.device.processed
                                       └──▶ telemetry.device.dlq (mensagens rejeitadas)
```

O Telemetry Processing Service está explicado em [docs/telemetry-processing.md](docs/telemetry-processing.md).

### Tópicos Kafka

Criados no arranque pelo `kafka-init` (3 partições cada):

| Tópico                       | Conteúdo                                                        | Retenção |
|------------------------------|-----------------------------------------------------------------|----------|
| `telemetry.device.raw`       | payload MQTT tal e qual (bytes); **chave = tópico MQTT de origem** | 7 dias   |
| `telemetry.device.processed` | telemetria validada e normalizada                               | 7 dias   |
| `telemetry.device.dlq`       | mensagens que o processamento rejeitou                          | 30 dias  |
| `fleet.alerts`               | alertas da frota                                                | 7 dias   |

A chave do `telemetry.device.raw` é o tópico MQTT (ex.: `kinetiq/bikes/MB-2026-042/telemetry` ou
`heartbox/heart/bpm`). Assim, quem consome sabe de onde veio cada mensagem e as mensagens do mesmo
dispositivo ficam na mesma partição, por ordem.

A DLQ tem tantas partições como o `raw` porque o `DeadLetterPublishingRecoverer` do Spring Kafka
envia cada mensagem para a mesma partição de onde ela veio.

### Connectors

As configs estão em [infra/kafka-connect/connectors/](infra/kafka-connect/connectors/) (um ficheiro
por connector, o nome do ficheiro é o nome do connector) e são registadas automaticamente pelo
`kafka-connect-init`. Depois de editar um JSON, ou se um connector aparecer `FAILED`:

```bash
docker compose up kafka-connect-init                    # regista/atualiza e reinicia tasks FAILED
curl localhost:8083/connectors/mqtt-source-telemetry/status
```

O `mqtt-source-telemetry` copia para o `telemetry.device.raw`:

- `kinetiq/bikes/<bikeId>/telemetry`: formato do KinetiQ (simuladores, JSON);
- `heartbox/gps/+`, `heartbox/heart/+`, `heartbox/alerts/+`, `heartbox/sensor/+`: sensores do PECI
  (ver abaixo). O `heartbox/cam/thermal_raw` (frames binários de 3 KB) fica de fora.

O `influxdb-sink-telemetry` grava o `telemetry.device.processed` no InfluxDB: ver [docs/telemetry-storage.md](docs/telemetry-storage.md).

Notas sobre o connector MQTT (stream-reactor):

- Não tem `connect.mqtt.client.id` de propósito. Se a config mudar com o Mosquitto em baixo, o
  cliente MQTT antigo não é fechado. Com um ID fixo, os dois clientes expulsam-se um ao outro em
  loop (`session taken over` nos logs do Mosquitto) e deixam de chegar dados ao Kafka. Se isto
  acontecer: `docker compose restart kafka-connect`.
- Se a task arrancar com o Mosquitto em baixo, fica `FAILED` e não recupera sozinha. Por isso o
  `kafka-connect-init` espera pelo Mosquitto, e voltar a corrê-lo reinicia a task.

### MQTT com TLS (porta 8883)

No 1.º arranque, o `mosquitto-certs` cria uma CA de desenvolvimento e um certificado para
`localhost`, `mosquitto` e `127.0.0.1`. Os clientes validam o broker com o `ca.crt`:

```bash
mosquitto_sub -h localhost -p 8883 --cafile infra/mosquitto/certs/ca.crt -t 'heartbox/#' -T 'heartbox/cam/#' -v
```

Para ligar por TLS a partir de outra máquina (ex.: `192.168.1.50`), pôr `MQTT_TLS_EXTRA_SAN=IP:192.168.1.50`
no `.env` e correr `docker compose up -d && docker compose restart mosquitto`.

Por agora todos os listeners aceitam ligações anónimas, porque os ESP32 do PECI ligam-se sem
utilizador/password. Os certificados são só para desenvolvimento e não vão para o git.

### Sensores do PECI (Mobile HeartBox)

As placas ESP32 do grupo 7 de PECI publicam em texto simples (não JSON). Nenhum tópico leva o ID
da caixa, por isso duas caixas ligadas ao mesmo broker misturam os dados.

| Placa         | Tópico MQTT                 | Payload                                       | Frequência        |
|---------------|-----------------------------|-----------------------------------------------|-------------------|
| ESP32-S3      | `heartbox/gps/coords`       | `40.630512,-8.657981` ou `Sem sinal GPS`      | 2 s               |
| ESP32-S3      | `heartbox/heart/bpm`        | `72` (45–150) ou `!` (elétrodos soltos)       | 5 s               |
| ESP32-S3      | `heartbox/alerts/fall`      | `ALERTA: Queda detetada`                      | quando acontece   |
| ESP32-S3-Zero | `heartbox/sensor/proximity` | `OBSTACULO_PERTO` / `CAMINHO_LIVRE`           | quando muda       |
| ESP32-CAM     | `heartbox/sensor/thermal`   | temperatura máxima em °C, ex.: `36.42`        | ~0,5 s            |
| ESP32-CAM     | `heartbox/cam/thermal_raw`  | frame 32×24 em float32 (3072 bytes)           | ~0,5 s            |

**Apontar as placas para o teu portátil.** A app Flutter do PECI grava nas placas o IP de um servidor
Azure que já não existe. O script [tools/heartbox_provision.py](tools/heartbox_provision.py) faz o
mesmo por Bluetooth, mas com o IP do teu portátil:

```bash
uv run tools/heartbox_provision.py --scan                 # ver que placas estão em modo BLE
uv run tools/heartbox_provision.py --ssid "MeuHotspot"    # pede a password; IP do portátil detetado
```

(Sem `uv`: `python3 -m pip install -r tools/requirements.txt` e
`python3 tools/heartbox_provision.py ...`.)

- O portátil e as placas têm de estar na mesma rede, com password (ver a secção sobre a eduroam abaixo).
- A ESP32-S3 aceita configuração a qualquer momento. A S3-Zero e a CAM só entram em modo BLE
  quando não conseguem ligar-se ao Wi-Fi guardado: desliga a rede que elas conhecem, reinicia-as e
  espera ~30 s.
- Cada placa reinicia ~5 s depois de receber o IP.

**Ver os dados a chegar em tempo real:**

```bash
docker compose logs -f mosquitto | grep "New client"     # as placas ligaram-se? (ESP32_S3_HEARTBOX, ESP32S3ZERO-HB-..., ESPCAM-HeartBox-...)
docker compose exec mosquitto mosquitto_sub -v -t 'heartbox/#' -T 'heartbox/cam/#'   # lado MQTT (-T esconde os frames binários da câmara)
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic telemetry.device.raw --property print.key=true   # lado Kafka
```

Ou no Kafka UI: http://localhost:8089 → Topics → `telemetry.device.raw` → Messages (modo Live).

### Keycloak: realm `kinetiq` (KIQ-70)

O realm é importado de [`infra/keycloak/kinetiq-realm.json`](infra/keycloak/kinetiq-realm.json) no arranque
do Keycloak, por isso toda a equipa tem os mesmos papéis, clientes e utilizadores. O import só acontece
se o realm ainda não existir: depois de alterar o ficheiro, apagar o realm na consola de admin
(http://localhost:8180, admin / admin) ou fazer `docker compose down -v`.

Utilizadores de teste (password = username):

| Utilizador   | Papel                    |
|--------------|--------------------------|
| `rider`      | `RIDER`                  |
| `operator`   | `FLEET_OPERATOR`         |
| `technician` | `MAINTENANCE_TECHNICIAN` |
| `analyst`    | `FLEET_ANALYST`          |

Clientes:

| Cliente       | Tipo                                  | Para quê |
|---------------|---------------------------------------|----------|
| `kinetiq-web` | público, Authorization Code + PKCE (S256), redirect `http://localhost:5173/*` | login da dashboard (KIQ-65) |
| `kinetiq-api` | confidencial, secret `kinetiq-api-dev-secret` | serviços internos (client credentials → papel `SYSTEM`) e tokens de teste com `curl` |
| `kinetiq-mobile` | público, Authorization Code + PKCE (S256), redirect `pt.ua.kinetiq.rider:/oauthredirect` | login da app móvel do rider (KIQ-48) |

O secret só serve para desenvolvimento local.

Obter um token e chamar o Fleet Management:

```bash
# token de um utilizador (ex.: operator)
TOKEN=$(curl -s http://localhost:8180/realms/kinetiq/protocol/openid-connect/token \
  -d grant_type=password -d client_id=kinetiq-api -d client_secret=kinetiq-api-dev-secret \
  -d username=operator -d password=operator | jq -r .access_token)

# token de serviço interno (papel SYSTEM)
TOKEN=$(curl -s http://localhost:8180/realms/kinetiq/protocol/openid-connect/token \
  -d grant_type=client_credentials -d client_id=kinetiq-api -d client_secret=kinetiq-api-dev-secret \
  | jq -r .access_token)

# pela API Gateway (como os clientes) ou diretamente no Fleet Management
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/bikes/MB-2026-001/state
curl -H "Authorization: Bearer $TOKEN" http://localhost:8081/bikes/MB-2026-001/state
```

Os serviços leem o papel de `realm_access.roles` e o id de quem pede do `sub` do token.

### App móvel do rider (KIQ-48)

App Flutter (Android e iOS) do rider, em `frontend/mobile/`. Como correr e o que usa dados reais ou de exemplo está em [docs/mobile-app.md](docs/mobile-app.md); num iPhone real, em [docs/mobile-iphone.md](docs/mobile-iphone.md).

### Ligar um serviço Spring Boot

Quando o serviço corre **no host** (IDE / `mvn spring-boot:run`, com Java 21 e Maven instalado):

```yaml
spring:
  kafka:
    bootstrap-servers: localhost:9092
  datasource:
    url: jdbc:postgresql://localhost:5432/kinetiq
    username: kinetiq
    password: kinetiq
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: http://localhost:8180/realms/kinetiq
```

Quando corre **dentro do compose**, os hosts mudam para `kafka:29092`, `postgres:5432` e `influxdb:8086`.
O Keycloak emite os tokens com issuer `http://localhost:8180/...`, ou com o `KEYCLOAK_PUBLIC_URL` do `.env`
se estiver definido (iPhone real, [docs/mobile-iphone.md](docs/mobile-iphone.md)); o `issuer-uri` do serviço
tem de ser o mesmo. Dentro do compose, usar
`jwk-set-uri: http://keycloak:8080/realms/kinetiq/protocol/openid-connect/certs`.

O Dockerfile de `backend/telemetry-processing` lê o schema partilhado em `docs/schemas/telemetry-schema.json`.
O Compose passa `docs/schemas` como contexto adicional `schemas`. Para construir a imagem diretamente,
executar a partir da raiz (com Docker BuildKit):

```bash
docker build --build-context schemas=docs/schemas -t kinetiq-telemetry-processing backend/telemetry-processing
```

Para consumir o `telemetry.device.raw`, usar `StringDeserializer` na chave (tópico MQTT) e
`ByteArrayDeserializer` no valor (os payloads dos sensores do PECI não são JSON).

### Testes rápidos

```bash
# Terminal 1: ver o que chega ao Kafka
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic telemetry.device.raw --property print.key=true

# Terminal 2: publicar como se fosse uma bicicleta...
docker compose exec mosquitto mosquitto_pub -t kinetiq/bikes/MB-2026-042/telemetry \
  -m '{"bikeId":"MB-2026-042","metrics":{"speed":18.5,"batteryLevel":77}}'

# ...ou como se fosse a HeartBox
docker compose exec mosquitto mosquitto_pub -t heartbox/heart/bpm -m 72
```

A mensagem da bicicleta acima está incompleta: chega ao `telemetry.device.raw`, mas o Telemetry Processing
envia-a para a DLQ. Para ver uma mensagem chegar ao `telemetry.device.processed`, usar o simulador
(ver [docs/telemetry-processing.md](docs/telemetry-processing.md)).

### Validar o pipeline de ingestão

Para um smoke test finito do percurso MQTT → Kafka e da DLQ, arrancar a infraestrutura
e o Telemetry Processing e executar, a partir da root do projeto:

```bash
docker compose up -d --wait influxdb
docker compose --profile app up -d --build kafka-connect-init telemetry-processing
uv run tools/smoke_test_pipeline.py
# Sem uv: python3 -m pip install -r tools/requirements.txt && python3 tools/smoke_test_pipeline.py
```

O teste verifica todas as tasks registadas do Kafka Connect antes e depois da publicação,
envia dois eventos com IDs únicos e confirma um em `telemetry.device.processed` e outro em
`telemetry.device.dlq` com `x-rejection-reason=SCHEMA_VIOLATION`. Usa as portas do host
(`localhost:1883`, `localhost:9092`, `localhost:8083`) e termina com código diferente de zero
se alguma etapa falhar. `--help` mostra as opções para outros endereços e timeouts.
O `bikeId` de teste é `MB-2026-999`, não registado por omissão, para não alterar posições
da frota em PostgreSQL. Os dois eventos ficam nos tópicos Kafka; apenas o válido segue
no tópico consumido pelo InfluxDB Sink.

O [tools/validate_ingestion.py](tools/validate_ingestion.py) lê o `telemetry.device.raw` e verifica os
critérios de aceitação para as mensagens das bicicletas (as da HeartBox são ignoradas):

| Verificação | Como |
|---|---|
| Sem corrupção | cada payload é JSON válido, cumpre o [schema](docs/schemas/telemetry-schema.json) e a chave Kafka corresponde ao `bikeId` |
| 5 bicicletas a 1 msg/s | n.º de bicicletas e intervalo mediano entre mensagens de cada uma (±20%) |
| Latência < 100 ms | timestamp do registo no Kafka − timestamp do payload (hora de publicação MQTT); critério no p95, mostra também p50/p99/máx |
| Sem perdas | com `--expected-per-bike N`, cada bicicleta tem de ter N `eventId` distintos no Kafka |
| Duplicados | `eventId` repetidos (o QoS 1 permite-os); só informativo |

Termina com código 0 se tudo passar e 1 se algum critério falhar.

```bash
docker compose up -d --build                    # infraestrutura (esperar por "healthy")

# Terminal 1: começa a ler o Kafka (termina sozinho quando chegarem todas as mensagens)
uv run tools/validate_ingestion.py --expected-per-bike 60

# Terminal 2: 5 bicicletas, 1 mensagem/s cada, 60 mensagens por bicicleta
docker compose run --rm -e SIM_INTERVAL_SECONDS=1 simulator --messages-per-bike 60
```

Sem `uv`: `python3 -m pip install -r tools/requirements.txt` e depois
`python3 tools/validate_ingestion.py ...`. O mesmo ficheiro fixa as dependências das ferramentas Python
para o smoke test; `uv run` usa as mesmas versões fixas declaradas nos scripts.
Para analisar mensagens que já passaram, usar `--since-seconds 120` (últimos 2 minutos).
Ver todas as opções com `--help`.

**Resiliência a desconexões.** Repetir o teste com `--duration 150` e, a meio da simulação, num
terceiro terminal:

```bash
docker compose restart mosquitto        # o simulador e o connector perdem a ligação ao broker
docker compose restart kafka-connect    # o connector MQTT -> Kafka é reiniciado
```

O validador mostra se houve mensagens perdidas, duplicadas ou corrompidas. O simulador espera até
`MQTT_TIMEOUT_SECONDS` (10 s) pela ligação; se o broker estiver em baixo mais tempo, termina com erro.
O connector usa sessões MQTT limpas (`connect.mqtt.clean` fica no valor por omissão e não há
`client.id` fixo, ver "Connectors"): o que for publicado enquanto ele está desligado do Mosquitto não
lhe fica guardado. Se o validador mostrar perdas depois de um reinício, a causa provável é esta.

### Testes de stress e escalabilidade (KIQ-54)

O [tools/stress_test_pipeline.py](tools/stress_test_pipeline.py) sobe a cadência MQTT por patamares
(250 → 1000 msg/s) até ao ponto de rutura (RNF14, RNF15). O
[tools/scalability_test.py](tools/scalability_test.py) mede o débito do Telemetry Processing com 1, 2 e 3
réplicas no mesmo consumer group (RNF16, RNF18). Argumento arquitetural, limites, como correr e
resultados: [docs/scalability.md](docs/scalability.md).

### Ligar hardware real ao broker MQTT

O dispositivo liga-se ao **IP da máquina que corre o Docker** (ex.: `192.168.x.y:1883`), nunca a `localhost`.
O IP vê-se com `ip -4 addr` (Linux) / `ipconfig` (Windows).

A **eduroam isola os clientes entre si** e o ESP32 não suporta facilmente WPA2-Enterprise, por isso o
hardware não consegue chegar ao broker por lá. Usar um hotspot (telemóvel ou portátil) e ligar
o portátil e o dispositivo à mesma rede.
