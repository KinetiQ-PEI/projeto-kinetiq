# Testes de stress e prova arquitetural de escalabilidade (KIQ-54)

Este documento mostra, com argumentos e com medições, que o pipeline de telemetria cumpre os requisitos
de desempenho e escalabilidade:

| RNF | Requisito | Como é verificado |
|---|---|---|
| RNF14 | Latência broker → persistência / difusão ≤ 500 ms | `stress_test_pipeline.py`: p95 MQTT → `telemetry.device.processed` e InfluxDB completo |
| RNF15 | ≥ 500 msg/s contínuas, sem perdas | `stress_test_pipeline.py`: patamares até à rutura |
| RNF16 | Escalabilidade horizontal com consumidores sem estado no mesmo grupo | `scalability_test.py`: débito com 1, 2 e 3 réplicas |
| RNF18 | O broker retém as mensagens enquanto o processamento está em baixo | `scalability_test.py`: a fila é escrita com o serviço parado e é toda processada depois |

A latência da API REST (RNF13) já é medida no KIQ-52 (`ApiConcurrencyAndPerformanceIT`).

## 1. Argumento arquitetural

```
ESP32 / simulador ──MQTT──▶ Mosquitto ──▶ MQTT Source ──▶ telemetry.device.raw (3 partições, chave = bicicleta)
                                                              │  consumer group "telemetry-processing"
                                              ┌───────────────┼───────────────┐
                                              ▼               ▼               ▼
                                          réplica 1       réplica 2       réplica 3     (sem estado)
                                              └───────────────┼───────────────┘
                                                              ▼
                                            telemetry.device.processed (chave = bikeId)
                                                 │                 │                │
                                           InfluxDB Sink    fleet-management    WebSocket (live feed)
```

**O Telemetry Processing não tem estado.** O `TelemetryValidator` só guarda o schema e o leitor JSON:
cada mensagem é validada sozinha, sem histórico da bicicleta em memória. Qualquer réplica pode processar
qualquer mensagem. O progresso de cada réplica (offsets) fica no Kafka, no consumer group, e não na
instância. Uma réplica que morre é substituída por outra que retoma no último offset confirmado.

**O Kafka divide o trabalho.** Todas as réplicas usam o mesmo `group-id` (`telemetry-processing`).
O Kafka atribui as partições do `telemetry.device.raw` aos membros do grupo e reatribui-as quando uma
réplica entra ou sai. Escalar é só arrancar mais réplicas
(`docker compose --profile app up -d --scale telemetry-processing=3`), sem mudar código.

**A ordem por bicicleta mantém-se.** A chave do `raw` é o tópico MQTT, que identifica a bicicleta.
As mensagens de uma bicicleta vão sempre para a mesma partição, e cada partição só tem um consumidor
de cada vez. Com N réplicas, as mensagens de cada bicicleta continuam a ser processadas por ordem.
O `processed` usa a chave `bikeId` pela mesma razão.

**Nada se perde e reprocessar não estraga os dados.** O processador só confirma o offset do `raw`
depois de o Kafka confirmar a escrita no `processed` (`send(...).get()` com `acks=all`): é
*at-least-once*. Num rebalanceamento ou numa falha, algumas mensagens podem ser processadas duas vezes.
No InfluxDB isso não cria dados a mais: um ponto é identificado pela bicicleta e pelo timestamp, por
isso o duplicado substitui o original.

**O Kafka absorve picos e falhas.** Se o processamento ficar lento ou parar, as mensagens esperam no
`raw` (retenção de 7 dias) e o processamento recupera o atraso quando volta (RNF18).

**Cada réplica é observável.** O Prometheus descobre as réplicas por DNS (`dns_sd_configs` em
`infra/monitoring/prometheus.yml`). Com `--scale`, cada réplica tem as suas métricas e os painéis
somam todas. Antes, o nome resolvia para uma réplica ao acaso.

### Limites conhecidos

| Limite | Efeito | Como resolver |
|---|---|---|
| `telemetry.device.raw` tem 3 partições | No máximo 3 consumidores úteis; a partir da 4.ª réplica, as extra ficam sem partições (o teste mostra-o com `--replicas 1,2,3,4`) | Aumentar as partições (`kafka-topics.sh --alter --partitions 6`) antes de haver dados em produção, porque muda o mapeamento chave → partição |
| MQTT Source Connector com `tasks.max=1` | Uma só subscrição MQTT é a porta de entrada: limita a ingestão e é um ponto único de falha | Subscrições partilhadas do MQTT 5 (`$share/...`) ou vários connectors, cada um com um subconjunto de tópicos |
| InfluxDB Sink com `tasks.max=1` | Uma só task grava as 3 partições | Subir para `tasks.max=3`, só configuração |
| Um broker Kafka e RF=1 | Não há alta disponibilidade (é o ambiente de desenvolvimento) | 3 brokers com `replication.factor=3` e `min.insync.replicas=2` |
| Envio síncrono por mensagem | O débito por thread fica limitado pela latência de escrita no Kafka | Envio assíncrono com confirmação por lote, se o débito por réplica se tornar o gargalo |
| Uma só máquina | Gerador, Kafka e serviços disputam o mesmo CPU: os números são um mínimo, não a capacidade de produção | Correr o gerador noutra máquina (`--mqtt-host`, `--kafka-bootstrap`) |

## 2. Teste de stress (RNF14, RNF15)

O [`tools/stress_test_pipeline.py`](../tools/stress_test_pipeline.py) publica telemetria válida no
Mosquitto (QoS 1, como os dispositivos) em patamares de cadência crescente. Por omissão são 250, 500,
750 e 1000 msg/s, 60 s cada, distribuídos por 500 bicicletas. Em cada patamar mede:

| Métrica | Como |
|---|---|
| Perdas | eventos com PUBACK do broker que não chegaram ao `telemetry.device.processed` |
| Latência | timestamp do registo no `processed` − timestamp do payload; p50/p95/p99/máx |
| Cadência | mensagens publicadas por segundo (o gerador aguentou?) e processadas por segundo |
| Persistência | pontos no InfluxDB das bicicletas do teste e quantos segundos após o fim do patamar o InfluxDB fica completo (amostragem a cada 0,5 s) |

Um patamar passa sem perdas, com p95 < 500 ms, com o gerador a ≥ 95% da cadência pedida e com o
InfluxDB completo. O primeiro patamar que falha é o **ponto de rutura**. Cada execução usa IDs
`MB-9XXX-NNN` próprios, por isso não se mistura com a frota nem com execuções anteriores.

A latência é medida até ao `processed`, que é o tópico de onde o WebSocket difunde e que o InfluxDB
Sink grava. A gravação no InfluxDB é verificada à parte, porque o sink escreve em lotes e o InfluxDB não
guarda a hora de escrita de cada ponto.

## 3. Prova de escalabilidade (RNF16, RNF18)

O [`tools/scalability_test.py`](../tools/scalability_test.py) repete, para N = 1, 2 e 3 réplicas:

1. para o `telemetry-processing`;
2. escreve diretamente no `telemetry.device.raw` uma fila de 30 000 eventos. O MQTT fica de fora
   porque o que se quer medir é o andar que escala;
3. arranca N réplicas com **1 thread consumidora cada** (`TELEMETRY_LISTENER_CONCURRENCY=1`). Assim,
   N réplicas são N consumidores, e o débito sobe porque se juntaram réplicas e não threads;
4. mede o débito a que a fila passa para o `processed` e, a cada segundo, os membros do grupo e as
   partições de cada um.

O **débito estável** só conta os segundos em que o grupo já tem todos os consumidores úteis, para não
medir o arranque do Spring nem os rebalanceamentos. A prova passa se nenhuma execução perder mensagens,
se cada uma tiver o número esperado de consumidores ativos e se o débito com 3 consumidores for pelo menos
1,5× o de 1 réplica. No fim, o script repõe 1 réplica com a concorrência por omissão (3).

## 4. Como correr

```bash
docker compose up -d --wait influxdb
docker compose --profile app up -d --build --wait kafka-connect-init telemetry-processing
docker compose --profile simulation stop simulator          # não misturar o tráfego do simulador
docker compose --profile app --profile monitoring up -d     # opcional: Grafana em http://localhost:3000

uv run tools/stress_test_pipeline.py                        # ~5 min; relatório em target/kiq54-stress.json

# Escalabilidade: libertar o CPU (parar também contentores de outros projetos, ver `docker ps`)
docker compose --profile app stop kafka-connect fleet-management keycloak
uv run tools/scalability_test.py                            # ~3 min; relatório em target/kiq54-scalability.json
uv run tools/scalability_test.py --replicas 1,2,3,4         # mostra o teto das 3 partições
docker compose --profile app up -d kafka-connect fleet-management keycloak
```

Sem `uv`: `python3 -m pip install -r tools/requirements.txt` e `python3 tools/...`. As duas ferramentas
terminam com código 0 se os critérios passarem. Para procurar a rutura acima de 1000 msg/s:
`--rates 1000,1500,2000,3000 --keep-going`. Ver todas as opções com `--help`.

Durante os testes, o Grafana mostra o lag do consumer group e as mensagens processadas. São boas
capturas de ecrã para a apresentação.

## 5. Resultados

Máquina: ThinkPad T480s (4 núcleos / 8 threads, 16 GB RAM), Ubuntu, tudo em Docker na mesma máquina ·
Data: 13/12/2026 · Branch: `feature/KIQ-54-stress-scalability`

### Stress

| msg/s pedidas | enviadas | perdidas | processadas/s | p95 (ms) | p99 (ms) | InfluxDB completo após (s) | Resultado |
|---|---|---|---|---|---|---|---|
| 250 | 14 999 | 0 | 250 | 13 | 19 | 0,36 | OK |
| 500 | 29 998 | 0 | 500 | 28 | 48 | 0,18 | OK |
| 750 | 44 998 | 0 | 750 | 41 | 52 | 0,50 | OK |
| 1000 | 59 998 | 0 | 1000 | 89 | 135 | 0,52 | OK |

Máxima cadência sustentada: 1000 msg/s, o dobro do RNF15, sem perdas nem duplicados. Ponto de rutura:
não atingido até 1000 msg/s. O p95 fica 5x abaixo do limite do RNF14 e o InfluxDB fica completo menos de
0,6 s após cada patamar. A latência sobe com a carga (p95 de 13 para 89 ms), mas é estável dentro de cada
patamar: as janelas de 10 s a 1000 msg/s variam entre 51 e 139 ms, sem atraso acumulado.

### Escalabilidade

Executada com o Kafka Connect, a fleet-management, o Keycloak e os contentores de outros projetos parados.

| Réplicas | Consumidores úteis | Débito estável (msg/s) | Speedup | Escoamento (s) | Perdidas | Partições por réplica |
|---|---|---|---|---|---|---|
| 1 | 1 | 922 | 1,00× | 34 | 0 | c1: 0, 1, 2 |
| 2 | 2 | 1263 | 1,37× | 27 | 0 | c1: 0, 1 · c2: 2 |
| 3 | 3 | 1505 | 1,63× | 23 | 0 | c1: 0 · c2: 1 · c3: 2 |

- **RNF16:** o débito sobe com as réplicas (1,63× com 3 consumidores) e o Kafka distribui as partições
  pelos membros do grupo sem configuração extra. Numa execução com 4 réplicas, a 4.ª ficou sem
  partições (`c4: []`): o limite são as 3 partições do `raw`.
- **RNF18:** em todas as execuções, as 30 000 mensagens escritas com o serviço parado foram processadas
  depois, sem perdas nem duplicados.
- **Porque não é 3x:** o Kafka corre na mesma máquina e o trabalho dele cresce com o débito. Com 1 réplica,
  o `docker stats` já mostrava o Kafka a ~250% de CPU e a réplica a ~300% (contando o GC e o JIT). Com os
  4 núcleos ocupados, cada réplica nova acrescenta menos. A primeira tentativa, com um contentor de outro
  projeto a gastar ~3 núcleos, ficou plana em ~1100 msg/s com 1, 2 ou 3 réplicas. O speedup mede a
  máquina tanto como o serviço: com o broker e as réplicas em máquinas diferentes, o teto passa a ser o
  número de partições.
- Os números variam entre execuções no mesmo portátil (1 réplica: 922 a 1302 msg/s), por isso o que
  conta é a relação entre as linhas medidas na mesma execução.
