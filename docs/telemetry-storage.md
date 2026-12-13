# Gravação da telemetria (InfluxDB e `bike_positions`)

A telemetria validada (`telemetry.device.processed`) é gravada em dois sítios:

| Onde | O quê | Quem grava |
|---|---|---|
| InfluxDB, bucket `telemetry`, measurement `bike_telemetry` | todas as leituras, uma série por bicicleta (30 dias) | connector `influxdb-sink-telemetry` (Kafka Connect) |
| InfluxDB, bucket `telemetry_hourly` | médias por hora de cada bicicleta (400 dias) | task `telemetry_hourly_downsample` do InfluxDB |
| PostgreSQL, tabela `bike_positions` | só a última leitura de cada bicicleta, com a zona | Fleet Management (`BikePositionListener`) |

```
telemetry.device.processed ──▶ influxdb-sink-telemetry ──▶ InfluxDB telemetry ──task 1h──▶ telemetry_hourly
                           └──▶ Fleet Management ──▶ bike_positions ──▶ GET /bikes, mapa, viagens
```

## InfluxDB

O connector é o InfluxDB Sink da Confluent. Escreve pela API v1 com o utilizador `kafka-connect`, que o
`infra/influxdb/init/10-kinetiq-setup.sh` cria. A password não está no JSON: vem da variável
`INFLUXDB_SINK_PASSWORD` (`${env:...}` no connector).

O connector só cria tags a partir de um campo `tags`, que tem de ser um mapa, e ignora campos dentro
de outros objetos. Por isso a mensagem passa por quatro SMTs antes de ser escrita:

| SMT | O que faz |
|---|---|
| `Flatten` (Kafka) | `location.latitude` → `location_latitude`, etc. |
| `ReplaceField` (Kafka) | fica só com os campos que interessam e dá-lhes os nomes finais (`speed_kmh`, `battery_level`...) |
| `Cast` (Kafka) | números decimais passam a float e a bateria a inteiro (ver abaixo) |
| `FieldToTag` (nossa, [infra/kafka-connect/transforms/](../infra/kafka-connect/transforms/)) | `bikeId` → `tags.bike_id` |

Sem a tag `bike_id`, as bicicletas ficavam todas na mesma série: as médias por hora misturavam-nas, e
duas leituras com o mesmo timestamp apagavam-se uma à outra.

A SMT é compilada dentro do `Dockerfile` do Kafka Connect, por isso não há jars no repositório.

Se o InfluxDB falhar, o connector tenta 20 vezes, de 30 em 30 s (cerca de 10 min). Depois fica
`FAILED`, sem perder mensagens. Para voltar a pôr a correr: `docker compose up kafka-connect-init`.

## `bike_positions`

O `BikePositionListener` (grupo `fleet-management-bike-positions`) grava cada leitura num só comando SQL:

- a zona vem de `zone_for_point` (a mais específica: zona proibida > hub > área de operação);
- uma leitura mais antiga ou igual à que lá está (repetida ou fora de ordem) é ignorada;
- sem odómetro na mensagem, fica o último conhecido (o `TripRecorder` precisa dele para a distância);
- uma bicicleta que não está registada na tabela `bikes` é ignorada, com um aviso no log (uma vez por bicicleta).

Se o PostgreSQL estiver em baixo, o listener repete a mesma mensagem (1 s, 2 s, 4 s... até 30 s) até
ele voltar, sem perder nada.

No primeiro arranque lê o tópico desde o início (`earliest`): fica logo com a última posição de cada
bicicleta dos últimos 7 dias.

## Como correr

```bash
docker compose up -d
docker compose --profile app up -d --build fleet-management
docker compose up kafka-connect-init          # regista o MQTT Source e o InfluxDB Sink
docker compose run --rm simulator --messages-per-bike 30
```

O Telemetry Processing (KIQ-66) também tem de estar a correr, para haver mensagens no `processed`.

**Já tinhas o InfluxDB de antes?** O script de setup só corre com o volume vazio. Se o `influx v1 auth
list` não mostrar o utilizador `kafka-connect`, o connector falha com `401`. Nesse caso, apagar o volume
(perde a telemetria que lá está):

```bash
docker compose rm -s -f influxdb
docker volume rm kinetiq_influxdb-data
docker compose up -d influxdb
docker compose up kafka-connect-init
```

## Como testar

**`GET /bikes`**: a 8081 não está publicada no host, por isso o pedido é feito de dentro da rede do
Docker. A bateria, a posição e a zona mudam a cada leitura:

```bash
docker run --rm --network kinetiq_default curlimages/curl:8.17.0 -s http://fleet-management:8081/bikes
```

**InfluxDB**: quantas leituras há por bicicleta:

```bash
docker compose exec influxdb influx query 'from(bucket:"telemetry") |> range(start:-1h)
  |> filter(fn:(r) => r._field == "battery_level") |> group(columns:["bike_id"]) |> count()'
```

**Task de hora a hora**: para não esperar uma hora, pode correr-se já:

```bash
TASK=$(docker compose exec influxdb influx task list --hide-headers | cut -f1)
curl -X POST -H 'Authorization: Token kinetiq-dev-token' -H 'Content-Type: application/json' \
  --data '{}' "localhost:8086/api/v2/tasks/$TASK/runs"
docker compose exec influxdb influx query 'from(bucket:"telemetry_hourly") |> range(start:-1d)'
```

**Testes automáticos**:

```bash
cd backend/fleet-management && mvn verify      # unitários + upsert num PostGIS real (Testcontainers)
cd infra/kafka-connect/transforms && mvn test  # SMT FieldToTag
```

O teste do upsert (`BikePositionRepositoryIT`) precisa de Docker: sobe um PostGIS descartável, que é
apagado no fim. Só corre com `mvn verify`; o `mvn test` corre só os unitários, sem Docker.

## Limitações conhecidas

- **Odómetro do simulador:** volta a 0 sempre que o simulador reinicia. A `distance_km` da task é o
  máximo menos o mínimo do odómetro na hora, por isso a hora em que houve um reinício fica com uma
  distância errada, tal como o `distance_km` de uma viagem nessa altura. Com bicicletas reais isto não
  acontece. A analítica (KIQ-53) deve ter isto em conta enquanto se usar o simulador.
- **Tipos no InfluxDB:** cada field fica com o tipo da primeira escrita, e um tipo diferente é
  recusado (conflito integer/float). Por isso a SMT `Cast` converte sempre `latitude`, `longitude`,
  `speed_kmh` e `odometer_km` para float e `battery_level` para inteiro: um `"speed": 0` entra como
  `0.0`. Uma bateria com decimais (`87.5`) é truncada para `87`, mas o schema já diz que é um inteiro.
- **Licença do InfluxDB Sink:** não é open source. Ver [a secção abaixo](#licença-do-influxdb-sink).
- **Só bicicletas registadas** têm linha em `bike_positions` (chave estrangeira para `bikes`). No
  InfluxDB entram todas.

## Licença do InfluxDB Sink

**Decisão da equipa (10/12/2026): fica o InfluxDB Sink da Confluent, versão 1.2.12.**

- A licença é a "Confluent Software Evaluation License": é para avaliação, não é open source.
- A versão 1.2.12 não verifica licença: não cria o tópico `_confluent-command`, não tem a opção
  `confluent.license` e não escreve nada sobre trial nos logs. Por isso não para ao fim de 30 dias.
- Está deprecated: deixa de ter suporte quando acabar o suporte do Confluent Platform 8.2.

**Lembretes:**

- [ ] **Não subir a versão** (`INFLUXDB_VERSION` no `infra/kafka-connect/Dockerfile`) sem confirmar que
  a nova versão também não pede licença. Versões mais recentes podem precisar de `confluent.license`.
- [ ] **Depois de mudar a versão ou a imagem do Kafka Connect**, confirmar que continua sem licença:
  ```bash
  docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list | grep _confluent-command   # não deve aparecer nada
  docker compose logs kafka-connect | grep -i -E "licen|trial"                                                                   # não deve aparecer nada
  ```
- [ ] **Antes da entrega final**, voltar a ver se a decisão se mantém (ex.: se o projeto passar a ser
  público ou usado fora da UA).
- [ ] **Se for preciso trocar**, a alternativa é o Telegraf (MIT): lê do Kafka (`kafka_consumer`), faz
  o parse do JSON com o `bikeId` como tag e tipos fixos (`json_v2`), e escreve no InfluxDB pela API v1
  com o mesmo utilizador. Tem de manter a measurement `bike_telemetry` e os nomes e tipos dos fields
  ([data-model.md](data-model.md), secção 2), porque a task `telemetry_hourly_downsample` depende deles.
