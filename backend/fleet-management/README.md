# Fleet Management Service · Máquina de estados do ciclo de vida

Serviço Spring Boot que gere o estado de cada bicicleta (RF06): que estados existem, que mudanças são
permitidas, quem as pode pedir, o histórico de cada mudança (RF07) e o aviso aos outros serviços pelo Kafka.

## Diagrama de estados

```mermaid
stateDiagram-v2
    direction LR
    [*] --> AVAILABLE : registo da bicicleta
    AVAILABLE --> IN_USE : START_TRIP
    IN_USE --> AVAILABLE : END_TRIP
    AVAILABLE --> IN_MAINTENANCE : SEND_TO_MAINTENANCE
    IN_MAINTENANCE --> AVAILABLE : COMPLETE_REPAIR
    AVAILABLE --> RETIRED : RETIRE
    IN_MAINTENANCE --> RETIRED : RETIRE
    RETIRED --> [*]
```

## Tabela de transições

Qualquer combinação que não esteja nesta tabela é recusada.

| De | Evento | Para | Quem pode pedir | Exemplo |
|---|---|---|---|---|
| AVAILABLE | `START_TRIP` | IN_USE | Rider, sistema | O rider lê o QR code e desbloqueia a bicicleta |
| IN_USE | `END_TRIP` | AVAILABLE | Rider, sistema | O rider estaciona num hub e termina a viagem |
| AVAILABLE | `SEND_TO_MAINTENANCE` | IN_MAINTENANCE | Sistema, operador, técnico | O módulo de ML deteta uma anomalia e abre um ticket |
| IN_MAINTENANCE | `COMPLETE_REPAIR` | AVAILABLE | Técnico | Reparação feita, a bicicleta volta à frota |
| AVAILABLE | `RETIRE` | RETIRED | Operador | Fim de vida |
| IN_MAINTENANCE | `RETIRE` | RETIRED | Operador, técnico | Dano sem reparação possível |

O papel "sistema" (`SYSTEM`) é usado pelos serviços internos, como o módulo de ML ou as regras de alerta.

**Regras importantes:**
- `RETIRED` é **final**: uma bicicleta retirada não volta à frota. O histórico fica guardado.
- Uma bicicleta **em uso não pode ser retirada** diretamente. Primeiro a viagem termina ou a bicicleta vai para manutenção.
- Uma bicicleta **em manutenção não pode iniciar uma viagem**.
- Uma bicicleta entra sempre na frota como `AVAILABLE`.
- Quando é aberto um ticket de manutenção, a bicicleta passa logo a `IN_MAINTENANCE`, sem esperar que um técnico o aceite. Assim sai de circulação o mais cedo possível.
- Uma bicicleta **em uso nunca vai diretamente para manutenção**: a viagem termina primeiro. Se o ticket for aberto
  a meio de uma viagem, a bicicleta continua em uso e, no `END_TRIP`, vai logo para `IN_MAINTENANCE` em vez de
  `AVAILABLE` (na mesma transação, por isso nunca fica disponível). O rider que reporta uma avaria faz as duas
  coisas de uma vez (`POST /bikes/{bikeId}/breakdown`). Ver "Tickets de manutenção" abaixo.

## Porque se pede um *evento* e não um *estado*

O cliente não diz "põe esta bicicleta em `AVAILABLE`". Diz o que aconteceu, por exemplo `COMPLETE_REPAIR`.
Assim a regra fica toda num só sítio (`BikeLifecycleStateMachine`). Por exemplo, voltar a `AVAILABLE` por
`END_TRIP` só o rider pode pedir, e por `COMPLETE_REPAIR` só o técnico; com um simples "mudar estado" isto
não se distinguia.

## Como está organizado

```
src/main/java/pt/ua/kinetiq/fleet/lifecycle/
├── domain/       regra pura, sem Spring nem base de dados
│   ├── BikeState, LifecycleEvent, ActorRole
│   ├── Transition                       uma linha da tabela
│   └── BikeLifecycleStateMachine         a tabela e a validação
├── persistence/  entidades JPA (bikes, bike_state_transitions) e repositórios
├── service/      BikeLifecycleService: valida, grava estado + histórico e prepara o evento, numa transação
├── events/       BikeStateChangedEvent e envio para o Kafka depois do commit
└── api/          endpoints REST e tradução dos erros para HTTP
src/main/resources/db/migration/V1__bike_lifecycle.sql   tabelas (Flyway)
../../docs/schemas/bike-state-changed-schema.json         contrato do evento Kafka
```

## Endpoints

| Método | Caminho | Para quê |
|---|---|---|
| `GET` | `/bikes/{bikeId}/state?role=RIDER` | Estado atual e eventos que esse papel pode pedir (para a interface mostrar só os botões válidos) |
| `POST` | `/bikes/{bikeId}/transitions` | Pede uma mudança de estado |
| `GET` | `/bikes/{bikeId}/transitions` | Histórico, do mais recente para o mais antigo |

Exemplo:

```bash
curl -X POST http://localhost:8081/bikes/MB-2026-001/transitions \
  -H 'Content-Type: application/json' \
  -d '{"event": "SEND_TO_MAINTENANCE", "actorRole": "SYSTEM", "actorId": "ml-module", "reason": "Battery draining 3x faster"}'
```

Respostas:

| Código | Quando |
|---|---|
| `200` | Transição feita. Devolve o novo estado e os próximos eventos permitidos. |
| `400` | Pedido mal formado (evento inexistente, campo em falta). |
| `403` | A transição existe mas esse papel não a pode pedir (ex.: um rider a retirar uma bicicleta). |
| `404` | A bicicleta não está registada. |
| `409` | A transição não existe a partir do estado atual (devolve `allowedEvents`), ou a bicicleta mudou de estado ao mesmo tempo por outro pedido. |

Por agora, `actorRole` e `actorId` vêm no corpo do pedido. Quando o Keycloak e a API Gateway estiverem
ligados, passam a ser lidos do token JWT.

## Registo das bicicletas (KIQ-58)

Pacote `registration/`. Os dados de registo ficam na tabela `bikes`, em colunas acrescentadas pela
`V3__bike_registration.sql`. Só o `FLEET_OPERATOR` regista e edita bicicletas.

| Método | Caminho | O que faz |
|---|---|---|
| `POST` | `/bikes` | Regista uma bicicleta. Fica `AVAILABLE`. Responde 201 com `Location: /bikes/{bikeId}` |
| `GET` | `/bikes/{bikeId}` | Ficha da bicicleta: número de série, IMEI, modelo, hub, estado, quando e por quem foi registada |
| `PATCH` | `/bikes/{bikeId}` | Muda o IMEI, o modelo ou o hub (só os campos enviados). O número de série não muda |

| Situação | Resposta |
|---|---|
| Papel que não é `FLEET_OPERATOR` | 403 |
| `bikeId`, número de série ou IMEI já registados | 409 |
| Editar uma bicicleta `RETIRED` | 409 |
| Hub que não existe ou não é uma zona `HUB` | 400 |
| `bikeId` fora do formato `MB-AAAA-NNN`, IMEI sem 15 dígitos | 400 |
| Bicicleta não registada (`GET`/`PATCH`) | 404 |

```bash
curl -i -X POST http://localhost:8081/bikes \
  -H 'Content-Type: application/json' \
  -d '{"bikeId": "MB-2026-006", "serialNumber": "KQ-2026-006", "imei": "356938035643809",
       "model": "KinetiQ City e-bike", "homeHub": "STATION_HUB",
       "actorRole": "FLEET_OPERATOR", "actorId": "op-1"}'

curl http://localhost:8081/bikes/MB-2026-006
```

O IMEI e o hub podem ficar vazios no registo e ser preenchidos depois com `PATCH`. O registo não entra no
histórico de estados (não é uma transição): fica em `registered_at` e `registered_by`. As 5 bicicletas
do simulador recebem dados de registo de exemplo na V3.

**Simulador e bicicletas registadas.** A telemetria, os alertas, as posições e as viagens só são gravados
para bicicletas que existem na tabela `bikes`. A V3 só tem as 5 do simulador por omissão
(`MB-2026-001` a `005`). Com `SIM_BIKE_COUNT` maior, registar primeiro as que faltam, por exemplo
para 10 bicicletas:

```bash
for n in 006 007 008 009 010; do
  curl -s -o /dev/null -w "MB-2026-$n %{http_code}\n" -X POST http://localhost:8081/bikes \
    -H 'Content-Type: application/json' \
    -d "{\"bikeId\": \"MB-2026-$n\", \"serialNumber\": \"KQ-2026-$n\", \"model\": \"KinetiQ City e-bike\",
         \"homeHub\": \"LIBRARY_HUB\", \"actorRole\": \"FLEET_OPERATOR\", \"actorId\": \"setup\"}"
done
```

O ano dos IDs do simulador (`SIM_BIKE_YEAR`) está fixo em 2026 no `docker-compose.yml`, para não mudar
sozinho a 1 de janeiro.

## Tickets de manutenção e alertas (KIQ-69)

| Método | Caminho | Para quê |
|---|---|---|
| `GET` | `/alerts?status=open` | Alertas em aberto, com `handling`: `OPEN`, `ACKNOWLEDGED` ou `TICKET_OPEN` |
| `POST` | `/alerts/{alertId}/acknowledge` | Marcar um alerta como visto |
| `GET` | `/maintenance-tickets[?status=OPEN\|CLAIMED\|RESOLVED]` | Fila do técnico |
| `POST` | `/maintenance-tickets` | Abrir ticket (`bikeId`, `alertId` opcional, `reason`, `actorRole`, `actorId`) |
| `POST` | `/maintenance-tickets/{id}/claim` | O técnico aceita o ticket |
| `POST` | `/maintenance-tickets/{id}/resolve` | O técnico resolve: `REPAIRED` (volta à frota) ou `RETIRED` |
| `POST` | `/bikes/{bikeId}/breakdown` | O rider reporta uma avaria a meio da viagem |

O que acontece à bicicleta:

| Situação | Resultado |
|---|---|
| Ticket aberto com a bicicleta `AVAILABLE` | Passa logo a `IN_MAINTENANCE` |
| Ticket aberto com a bicicleta `IN_USE` | Continua em uso; no `END_TRIP` vai para `IN_MAINTENANCE` (a viagem fecha com `end_reason = MAINTENANCE`) |
| Avaria reportada pelo rider | Ticket + fim da viagem + `IN_MAINTENANCE`, numa só transação |
| Ticket resolvido como `REPAIRED` | `COMPLETE_REPAIR` → `AVAILABLE`, se não houver outro ticket por resolver |
| Ticket resolvido como `RETIRED` | `RETIRE` → `RETIRED` |

Só técnicos aceitam e resolvem tickets, e só o técnico que aceitou o ticket o pode resolver.

## Alertas da frota (KIQ-68)

O serviço gera os alertas a partir da telemetria validada e grava-os. As duas partes estão em
`pt.ua.kinetiq.fleet.alerts`:

```
telemetry.device.processed ──▶ TelemetryAlertsListener + AlertRules ──▶ fleet.alerts (chave = bikeId)
fleet.alerts (regras e ML) ──▶ FleetAlertsListener ──▶ tabelas alerts + fleet_events
```

| Alerta | Quando | Severidade | `zoneId` |
|---|---|---|---|
| `LOW_BATTERY` | Bateria abaixo de 15% / abaixo de 5% | `WARNING` / `CRITICAL` | Zona onde a bicicleta está, se houver |
| `UNAUTHORIZED_ZONE` | A bicicleta entra numa zona `RESTRICTED` (`zone_for_point`) | `WARNING` | Código da zona proibida |
| `CONNECTION_LOST` | Mais de 2 minutos sem telemetria da bicicleta | `INFO` | Última zona conhecida, se houver |

**Sem repetições:** cada alerta sai uma vez quando a condição começa. Um `LOW_BATTERY` por descida abaixo de
cada limite (a 14% sai `WARNING`, a 4% sai `CRITICAL`, e só volta a sair se a bateria subir e descer outra
vez); um `UNAUTHORIZED_ZONE` por entrada na zona; um `CONNECTION_LOST` por perda de ligação (volta a contar
quando chega telemetria).

O estado das regras fica em memória: depois de reiniciar o serviço, uma condição que já estava ativa volta a
gerar um alerta, e o `CONNECTION_LOST` só se aplica a bicicletas de que chegou telemetria desde o arranque.
O listener das regras tem grupo próprio e começa no fim do tópico, para não reavaliar telemetria antiga.

**Gravação:** o `alertId` é a chave de `alerts` e de `fleet_events` (com `ON CONFLICT DO NOTHING`), por isso
um reenvio não duplica. A mensagem inteira fica em `fleet_events.payload`. Alertas inválidos ou de bicicletas
ou zonas que não existem na base de dados ficam no log e são ignorados. Não se usa o JDBC Sink porque as
mensagens não trazem schema (`docs/data-model.md`, secção 4).

| Variável | Valor por omissão | Para quê |
|---|---|---|
| `KINETIQ_ALERTS_CONNECTION_TIMEOUT` | `PT2M` | Tempo sem telemetria até `CONNECTION_LOST` |
| `KINETIQ_ALERTS_CONNECTION_CHECK_INTERVAL` | `PT15S` | De quanto em quanto tempo se procuram bicicletas sem sinal |

Para testar (precisa do Telemetry Processing a publicar em `telemetry.device.processed`):

```bash
docker compose --profile app --profile simulation up -d --build
docker compose exec postgres psql -U kinetiq -d kinetiq \
  -c "SELECT bike_id, alert_type, severity, zone_code, details, occurred_at FROM alerts ORDER BY occurred_at DESC;"
docker compose stop simulator    # ~2 min depois aparece um CONNECTION_LOST por bicicleta
```

## Evento no Kafka

Cada mudança de estado publica uma mensagem no tópico **`fleet.events.status`** (chave = `bikeId`, para as
mudanças da mesma bicicleta chegarem por ordem). O formato está em `docs/schemas/bike-state-changed-schema.json`, na raiz do repositório.
O WebSocket Service consome-o para atualizar o mapa e as dashboards ao vivo.

A mensagem só é enviada **depois** de a base de dados confirmar a mudança. Limitação conhecida: se o Kafka
estiver em baixo nesse momento, o estado fica gravado mas a mensagem perde-se. A solução seguinte seria o
padrão *transactional outbox*.

## Correr e testar

Requisitos: Java 21 e Maven 3.9+.

```bash
mvn test                  # testes (não precisam de Docker, base de dados nem Kafka)
docker compose up -d      # na raiz do repositório: Postgres + Kafka
mvn spring-boot:run       # arranca em http://localhost:8081
```

Os testes cobrem:
- **Máquina de estados:** as 100 combinações possíveis (4 estados × 5 eventos × 5 papéis), comparadas com
  uma especificação escrita à parte. Também confirmam que `RETIRED` é final e que todos os estados são alcançáveis.
- **Serviço:** uma transição válida grava o estado, o histórico e o evento. Uma inválida ou sem permissão não altera nada.
- **API:** os códigos 200, 400, 403, 404 e 409.
- **Alertas:** cada regra, a não-repetição, a leitura da telemetria e a gravação (mensagens válidas, inválidas e
  recusadas pela base de dados).

## Integração no repositório

- O tópico `fleet.events.status` é criado pelo `kafka-init` do `docker-compose.yml` da raiz.
- O contrato do evento está em `docs/schemas/bike-state-changed-schema.json`.
- A tabela `bikes` é criada aqui só com as colunas do ciclo de vida. O resto do modelo de dados (zonas,
  posições, alertas, tickets, viagens, event store) está em `V2__fleet_data_model.sql`, explicado em
  `docs/data-model.md`. As colunas de registo (número de série, IMEI, modelo, hub) estão em
  `V3__bike_registration.sql`.
- As 5 bicicletas de exemplo (`MB-2026-001` a `005`, as mesmas do simulador) estão no fim de
  `V1__bike_lifecycle.sql`. **Não apagar essas linhas:** a V1 já foi aplicada e o Flyway recusa-se a
  arrancar se uma migração aplicada mudar. Quando o registo estiver ligado, uma migração nova
  (`DELETE FROM bikes WHERE bike_id BETWEEN 'MB-2026-001' AND 'MB-2026-005'`, depois de apagar o que
  dependa delas) tira-as.
- O papel `FLEET_ANALYST` existe mas não pode pedir nenhuma transição: `GET /state?role=FLEET_ANALYST`
  devolve `allowedEvents: []`.

## Correr em Docker

```bash
docker compose --profile app up -d --build fleet-management   # na raiz do repositório
docker compose logs -f fleet-management
```

O serviço fica no perfil `app` para o `docker compose up` normal continuar rápido (só a infraestrutura).

**Segurança:** enquanto `actorRole` vier no corpo do pedido, qualquer um que chegue à porta 8081 pode
fazer-se passar por técnico ou operador. Por isso o `docker-compose.yml` **não publica** a 8081 no host:
só os outros contentores (API Gateway, Core API) lhe chegam, por `fleet-management:8081`. Para testar a
partir do host com `curl`, usar `mvn spring-boot:run`. Quando o Keycloak estiver ligado, o papel passa a
vir do token JWT e esta restrição deixa de ser necessária.
