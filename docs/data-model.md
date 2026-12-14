# Event store e modelos de dados

Onde fica cada dado do KinetiQ, com que forma e durante quanto tempo.

| Onde | O quê | Quem escreve | Retenção |
|---|---|---|---|
| **Kafka** (event store de curto prazo) | Todos os eventos: telemetria bruta e validada, alertas, mudanças de estado | MQTT Source, Telemetry Processing, Fleet Management (estado e regras de alerta), ML | 7 dias (DLQ: 30 dias) |
| **InfluxDB** `telemetry` | Telemetria validada, ponto a ponto, por bicicleta | InfluxDB Sink (a partir de `telemetry.device.processed`) | 30 dias |
| **InfluxDB** `telemetry_hourly` | Médias por hora de cada bicicleta | Task do InfluxDB, de hora a hora | 400 dias |
| **PostgreSQL + PostGIS** | Estado atual da frota, zonas, alertas, tickets, viagens e cópia dos eventos de domínio | Fleet Management Service, JDBC Sink (`fleet.events.status`) | Viagens: 90 dias depois do fim. Resto: enquanto a conta/bicicleta existir |

As retenções seguem o slide "What we collect and why" (GDPR). Nomes, emails e passwords ficam só no
Keycloak: as tabelas guardam apenas o id do utilizador (pseudónimo).

```mermaid
flowchart LR
    MQTT[ESP32 / simulador] -->|MQTT| K1[(telemetry.device.raw)]
    K1 --> TP[Telemetry Processing]
    TP --> K2[(telemetry.device.processed)]
    TP --> DLQ[(telemetry.device.dlq)]
    K2 -->|InfluxDB Sink| I1[(InfluxDB telemetry<br/>30 dias)]
    I1 -->|task horária| I2[(InfluxDB telemetry_hourly<br/>400 dias)]
    K2 -->|regras de alerta| FM[Fleet Management]
    FM --> K3[(fleet.events.status)]
    FM --> K4[(fleet.alerts)]
    ML[ML] --> K4
    FM --> PG[(PostgreSQL + PostGIS)]
    K3 -->|JDBC Sink| PG
    K4 -->|consumidor no Fleet Management| PG
```

## 1. Kafka: o event store

Todos os tópicos são criados pelo `kafka-init` do `docker-compose.yml`, com 3 partições.

| Tópico | Conteúdo | Chave | Contrato | Retenção |
|---|---|---|---|---|
| `telemetry.device.raw` | Payload tal como chegou por MQTT | tópico MQTT | `telemetry-schema.json` | 7 dias |
| `telemetry.device.processed` | Telemetria validada | `bikeId` | `telemetry-schema.json` | 7 dias |
| `telemetry.device.dlq` | Mensagens rejeitadas pela validação | igual ao raw | — | 30 dias |
| `fleet.alerts` | Alertas das regras e do ML | `bikeId` | `alert-schema.json` | 7 dias |
| `fleet.events.status` | Mudanças de estado das bicicletas | `bikeId` | `bike-state-changed-schema.json` | 7 dias |

A chave `bikeId` garante que os eventos da mesma bicicleta ficam na mesma partição e chegam por ordem.
Os 7 dias chegam para reprocessar depois de uma falha (RNF18). O que tem de durar mais é copiado para o
InfluxDB ou para a tabela `fleet_events` do PostgreSQL.

## 2. InfluxDB: séries temporais

Configurado por `infra/influxdb/init/10-kinetiq-setup.sh`, no primeiro arranque.

**Measurement `bike_telemetry`** (bucket `telemetry`, 30 dias)

| Tipo | Nome | Origem no evento | Exemplo |
|---|---|---|---|
| tag | `bike_id` | `bikeId` | `MB-2026-001` |
| field (float) | `latitude` | `location.latitude` | `40.6405` |
| field (float) | `longitude` | `location.longitude` | `-8.6538` |
| field (float) | `speed_kmh` | `metrics.speed` | `18.2` |
| field (integer) | `battery_level` | `metrics.batteryLevel` | `87` |
| field (float) | `odometer_km` | `metrics.odometer` | `2.41` |
| timestamp (ms) | — | `timestamp` | `1795519200000` |

Em *line protocol*:

```
bike_telemetry,bike_id=MB-2026-001 latitude=40.6405,longitude=-8.6538,speed_kmh=18.2,battery_level=87i,odometer_km=2.41 1795519200000
```

Só `bike_id` é tag. O estado (`status`) que o dispositivo envia não entra: o estado oficial é o da
máquina de estados, no PostgreSQL. `eventId` e `deviceId` também ficam de fora, porque só servem para
validar a mensagem e criariam séries a mais.

**Measurement `bike_telemetry_hourly`** (bucket `telemetry_hourly`, 400 dias), escrita pela task
`telemetry_hourly_downsample`: por bicicleta e por hora, `speed_kmh_mean`, `battery_level_mean` e
`distance_km` (diferença do odómetro na hora). Serve o BI e a previsão de procura sem guardar o detalhe
das posições. Com o simulador, a `distance_km` sai errada na hora em que ele reinicia (ver
[telemetry-storage.md](telemetry-storage.md#limitações-conhecidas)).

## 3. PostgreSQL + PostGIS: dados operacionais

Gerido pelo Flyway do Fleet Management Service (`backend/fleet-management/src/main/resources/db/migration/`):

| Migração | Conteúdo | Quem |
|---|---|---|
| `V1__bike_lifecycle.sql` | `bikes` (estado) e `bike_state_transitions` | Máquina de estados |
| `V2__fleet_data_model.sql` | Zonas, posições, alertas, tickets, viagens, event store, vistas | Modelos de dados |
| `V2_1__data_model_fixes.sql` | Correções da revisão: event store sem `DELETE` nem `TRUNCATE`, retenção e direito ao esquecimento, `zone_for_point`, zona proibida de exemplo | Modelos de dados |
| `V2_2__trip_end_reason.sql` | Motivo do fim da viagem e odómetro inicial | Registo de viagens |
| `V3__bike_registration.sql` | Colunas de registo da bicicleta (número de série, IMEI, modelo, hub, quem registou) | Registo individual (KIQ-58) |
| `V4__business_invariants.sql` | Invariantes de negócio verificados pela BD e vista `v_invariant_violations` | Invariantes (KIQ-51) |

```mermaid
erDiagram
    bikes ||--o{ bike_state_transitions : "histórico de estados"
    bikes ||--o| bike_positions : "última posição"
    bikes ||--o{ alerts : ""
    bikes ||--o{ maintenance_tickets : ""
    bikes ||--o{ trips : ""
    alerts |o--o{ maintenance_tickets : "origem"
    zones |o--o{ bike_positions : "está em"
    zones |o--o{ alerts : "zona violada"
    zones |o--o{ trips : "início / fim"
    zones |o--o{ bikes : "hub da bicicleta"

    bikes {
        varchar bike_id PK "MB-AAAA-NNN"
        varchar state "AVAILABLE, IN_USE, IN_MAINTENANCE, RETIRED"
        timestamptz state_changed_at
        varchar serial_number UK
        char imei UK "15 dígitos"
        varchar model
        int home_zone_id FK "hub"
        timestamptz registered_at
    }
    zones {
        int zone_id PK
        varchar code UK
        varchar kind "OPERATING_AREA, HUB, RESTRICTED"
        geometry area "Polygon 4326"
    }
    bike_positions {
        varchar bike_id PK, FK
        geometry location "Point 4326"
        smallint battery_level
        int zone_id FK
    }
    alerts {
        uuid alert_id PK
        varchar alert_type
        varchar severity "INFO, WARNING, CRITICAL"
        varchar zone_code FK
    }
    maintenance_tickets {
        uuid ticket_id PK
        varchar code UK "T-0001"
        varchar source "ML_ANOMALY, RULE, RIDER_REPORT, OPERATOR"
        varchar status "OPEN, CLAIMED, RESOLVED"
        varchar assigned_to "id Keycloak"
    }
    trips {
        uuid trip_id PK
        varchar rider_id "id Keycloak"
        geometry route "LineString 4326"
        real co2_saved_g
    }
    fleet_events {
        uuid event_id PK
        varchar topic
        jsonb payload
    }
```

| Tabela | Para quê | Regras garantidas pela base de dados |
|---|---|---|
| `zones` | Área de operação, hubs e zonas proibidas (geofencing, filtros por zona) | Código em maiúsculas; polígono válido; tipo de zona conhecido |
| `bike_positions` | Última posição de cada bicicleta, para o mapa e "que bikes estão nesta zona" | Bateria 0–100; velocidade 0–60 |
| `alerts` | Alertas recebidos de `fleet.alerts` | Tipo e severidade iguais ao schema; `UNAUTHORIZED_ZONE` exige zona; `alert_id` único (reenvios não duplicam) |
| `maintenance_tickets` | Fila do técnico (UC05–UC07). `source` diz de onde veio o ticket: `ML_ANOMALY`, `RULE` (regra de alerta), `RIDER_REPORT` ou `OPERATOR` | Cada estado do ticket tem os campos certos (ex.: `CLAIMED` exige técnico e hora); datas por ordem; código `T-0001` automático |
| `trips` | Viagens (UC12, CO₂, analytics) | No máximo **uma viagem em curso por bicicleta**; fim depois do início; rota só depois de terminar |
| `fleet_events` | Cópia durável dos eventos de domínio | **Só se acrescentam linhas**: `UPDATE`, `DELETE` e `TRUNCATE` dão erro (o `DELETE` só é permitido dentro das funções de retenção e de esquecimento); `event_id` único |

Também cria:
- `purge_expired_trips()`: apaga as viagens terminadas há mais de 90 dias e devolve quantas apagou.
  O Fleet Management deve chamá-la uma vez por dia.
- `purge_expired_fleet_events()`: apaga os eventos com mais de 400 dias (os eventos de estado trazem o
  `actorId` do rider). Também uma vez por dia.
- `forget_rider(rider_id)`: direito ao esquecimento. Apaga as viagens e os eventos do rider e tira o id
  dele do histórico de estados (a mudança de estado fica, sem dizer quem a pediu).
- `zone_for_point(ponto)`: a zona onde está um ponto. As zonas sobrepõem-se, por isso escolhe a mais
  específica: proibida > hub > área de operação (em empate, a mais pequena; se tiverem a mesma área, a de `zone_id` menor). Usar ao gravar
  `bike_positions.zone_id`.
- `v_fleet_state_counts`: número de bicicletas por estado (KPI do Overview).
- `v_bike_overview`: estado, bateria, posição, zona e tickets abertos de cada bicicleta (Bikes e Live map).
- 6 zonas de exemplo à volta do circuito do simulador: a área de operação `CAMPUS_AVEIRO`, os hubs
  `NORTH_CAMPUS`, `LIBRARY_HUB`, `STATION_HUB` e `SPORTS_HALL` (os nomes dos mockups) e a zona proibida
  `CONSTRUCTION_SITE`, que o circuito atravessa (para testar alertas `UNAUTHORIZED_ZONE`).

### Invariantes de negócio (V4, KIQ-51)

O serviço já cumpre estas regras. A V4 põe-nas também na base de dados, para um bug, um script ou um
`UPDATE` à mão não deixarem os dados inconsistentes. As regras que envolvem várias tabelas são
verificadas no `COMMIT` (constraint triggers `DEFERRABLE INITIALLY DEFERRED`), quando a transação já
gravou o estado, o histórico e a viagem.

| Regra | Como é garantida |
|---|---|
| Uma bicicleta `RETIRED` não muda mais de estado | trigger em `bikes` |
| `IN_USE` se e só se tem exatamente uma viagem aberta | constraint trigger em `bikes` e `trips` (+ o índice único `uq_trips_one_active_per_bike`) |
| Cada transição parte do estado em que a anterior deixou a bicicleta, e a última termina no estado atual | constraint trigger em `bike_state_transitions` |
| Um alerta tem no máximo um ticket por resolver | índice único `uq_tickets_one_unresolved_per_alert` |

`v_invariant_violations` lista o que estiver inconsistente (deve estar sempre vazia), incluindo o que a
BD não bloqueia: uma bicicleta `RETIRED` com tickets por resolver.

```sql
SELECT * FROM v_invariant_violations;
```

Consequência: `forget_rider()` falha se o rider estiver a meio de uma viagem (termina-se a viagem primeiro).

**Limite conhecido (consistência com o Kafka):** o evento `fleet.events.status` é enviado depois do
`COMMIT`. Se o Kafka estiver em baixo, a mudança de estado fica gravada mas o evento perde-se (fica só no
log). A solução é um *transactional outbox*: gravar o evento numa tabela na mesma transação e publicá-lo
a seguir. Fica para depois da MS4.

## 4. Ligação Kafka → bases de dados (sinks)

Os connectors ficam em `infra/kafka-connect/connectors/`. O que cada um tem de fazer:

| Connector | Lê de | Escreve em | Notas |
|---|---|---|---|
| InfluxDB Sink (`influxdb-sink-telemetry`) | `telemetry.device.processed` | `bike_telemetry` no bucket `telemetry` | InfluxDB Sink da Confluent 1.2.12 (licença de avaliação, ver [telemetry-storage.md](telemetry-storage.md#licença-do-influxdb-sink)), pela API v1: base de dados `telemetry`, utilizador `kafka-connect` (criado pelo script de setup). As SMTs `Flatten`, `ReplaceField`, `Cast` e `FieldToTag` (nossa) fazem do `bikeId` a tag `bike_id` e dos campos de `location` e `metrics` os fields da secção 2, sempre com os tipos dessa tabela |
| Consumidor do Fleet Management (`FleetAlertsListener`) | `fleet.alerts` | tabelas `alerts` e `fleet_events` | Insert por `alert_id`, com `ON CONFLICT DO NOTHING` (reenvios não duplicam); a mensagem inteira em `fleet_events.payload` |
| JDBC Sink | `fleet.events.status` | tabela `fleet_events` | Insert por `event_id`; o evento inteiro em `payload` |

A tabela `bike_positions` não usa connector: é o Fleet Management que lê o `telemetry.device.processed`
(precisa de `zone_for_point` e de ignorar mensagens fora de ordem, o que o JDBC Sink não faz).
Detalhes e como testar: [telemetry-storage.md](telemetry-storage.md).

**Atenção ao JDBC Sink:** só escreve mensagens que tragam schema (Avro, JSON Schema, ou JSON com o
envelope `{"schema": ..., "payload": ...}`). Os nossos produtores enviam JSON simples, por isso há duas
opções, a decidir com quem faz a pipeline:
1. os produtores passam a enviar o envelope com schema (ou usar Schema Registry com JSON Schema);
2. em vez do JDBC Sink, um consumidor Kafka no Fleet Management grava em `alerts` e `fleet_events`.
   Escreve pouco código e reutiliza as entidades que o serviço já tem.

Para o `fleet.alerts` ficou a opção 2 (KIQ-68): o `FleetAlertsListener` do Fleet Management grava em
`alerts` e `fleet_events`. As regras que geram os alertas também estão no Fleet Management (ver o README
do serviço).

## 5. Como ver os dados

```bash
docker compose exec postgres psql -U kinetiq -d kinetiq -c "SELECT * FROM v_bike_overview;"
docker compose exec influxdb influx query 'from(bucket:"telemetry") |> range(start:-10m) |> limit(n:5)'
```

O InfluxDB tem interface web em http://localhost:8086 (utilizador `kinetiq`, password do `.env`).
