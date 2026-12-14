# Telemetry Processing (KIQ-66)

Valida a telemetria das bicicletas antes de ela seguir para o resto do sistema.
Código em [backend/telemetry-processing](../backend/telemetry-processing).

```
telemetry.device.raw ──▶ Telemetry Processing ──┬──▶ telemetry.device.processed   (válidas)
                                                └──▶ telemetry.device.dlq         (inválidas, com o motivo)
```

## O que acontece a cada mensagem

| Mensagem no `raw` | Vai para | Chave |
|---|---|---|
| Chave `kinetiq/bikes/...` e válida | `telemetry.device.processed` | `bikeId` (as mensagens de cada bicicleta ficam por ordem) |
| Chave `kinetiq/bikes/...` e inválida | `telemetry.device.dlq` | a mesma do `raw` |
| Outra chave (ex.: `heartbox/...`) | lado nenhum (ignorada) | — |

O payload sai igual ao que entrou.

## O que é uma mensagem válida

Cumpre o [schema da telemetria](schemas/telemetry-schema.json):

- JSON bem formado, com todos os campos obrigatórios e sem campos a mais;
- `bikeId` no formato `MB-AAAA-NNN`;
- `batteryLevel` inteiro de 0 a 100; `speed` de 0 a 60 km/h;
- `latitude` de -90 a 90; `longitude` de -180 a 180;
- `timestamp` e `batteryLevel` escritos como inteiros (`77`, não `77.0`);
- o `bikeId` é o mesmo do tópico MQTT (`kinetiq/bikes/<bikeId>/telemetry`).

## Ver porque é que uma mensagem foi rejeitada

Cada mensagem da DLQ leva dois headers:

| Header | Exemplo |
|---|---|
| `x-rejection-reason` | `INVALID_JSON`, `SCHEMA_VIOLATION` ou `BIKE_ID_MISMATCH` |
| `x-rejection-detail` | `$.metrics.batteryLevel: must have a maximum value of 100` |

No Kafka UI (http://localhost:8089): Topics → `telemetry.device.dlq` → Messages → abrir a mensagem → Headers.

## Correr

```bash
docker compose --profile app up -d --build telemetry-processing
docker compose logs -f telemetry-processing      # cada rejeição aparece como WARN
```

Ou fora do Docker, com Java 21 e Maven: `mvn spring-boot:run` em `backend/telemetry-processing`.
O serviço expõe `GET /actuator/health` na porta 8080 apenas na rede interna do Compose;
não publica uma porta no host. Pode-se verificar o estado com `docker compose ps` ou
`docker compose exec telemetry-processing curl -fsS http://localhost:8080/actuator/health`.

## Testar

```bash
# Testes automáticos (não precisam de Docker)
cd backend/telemetry-processing && mvn test

# Simulador: as mensagens aparecem no telemetry.device.processed
docker compose run --rm simulator --messages-per-bike 3

# Mensagem inválida (bateria a 150): vai para a DLQ
docker compose exec mosquitto mosquitto_pub -t kinetiq/bikes/MB-2026-042/telemetry -m \
  '{"schemaVersion":"1.0","eventId":"6f1c2b9e-8d4a-4e6f-9b1a-2c3d4e5f6a7b","bikeId":"MB-2026-042","timestamp":1796000000000,"location":{"latitude":40.64,"longitude":-8.65},"metrics":{"speed":18.5,"batteryLevel":150},"status":"IN_USE"}'

# Ler a DLQ com os headers
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic telemetry.device.dlq --from-beginning --property print.headers=true --property print.key=true
```

## Bom saber

- **Primeiro arranque:** começa nas mensagens novas e não processa o que já estava no `raw`. Depois
  retoma sempre onde parou, por isso um reinício não perde mensagens.
- **Duplicados:** podem aparecer (o QoS 1 do MQTT duplica e o serviço é *at-least-once*). Quem lê o
  `processed` deve usar o `eventId` para os reconhecer.
- **Se o Kafka falhar:** o serviço tenta outra vez (1 s, 2 s, 4 s... até 30 s) e não manda nada para
  a DLQ, porque a mensagem não tem nada de errado.
- **HeartBox:** é ignorada porque não segue este schema nem diz a que bicicleta pertence.

## Configuração

| Variável | Por omissão |
|---|---|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` (no compose: `kafka:29092`) |
| `KINETIQ_TOPIC_TELEMETRY_RAW` | `telemetry.device.raw` |
| `KINETIQ_TOPIC_TELEMETRY_PROCESSED` | `telemetry.device.processed` |
| `KINETIQ_TOPIC_TELEMETRY_DLQ` | `telemetry.device.dlq` |
| `KINETIQ_TELEMETRY_BIKE_KEY_PREFIX` | `kinetiq/bikes/` (só estas chaves são validadas) |
