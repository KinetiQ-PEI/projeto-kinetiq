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
src/main/java/pt/ua/kinetiq/fleet/security/
├── SecurityConfig                resource server OAuth2 (JWT do Keycloak)
├── KeycloakRealmRoleConverter    realm_access.roles → ROLE_...
└── AuthenticatedActor            papel e id (sub) de quem fez o pedido
src/main/resources/db/migration/V1__bike_lifecycle.sql   tabelas (Flyway)
../../docs/schemas/bike-state-changed-schema.json         contrato do evento Kafka
```

## Endpoints

| Método | Caminho | Para quê |
|---|---|---|
| `GET` | `/bikes/{bikeId}/state` | Estado atual e eventos que o papel do token pode pedir (para a interface mostrar só os botões válidos) |
| `POST` | `/bikes/{bikeId}/transitions` | Pede uma mudança de estado |
| `GET` | `/bikes/{bikeId}/transitions` | Histórico, do mais recente para o mais antigo |

Todos os pedidos precisam de `Authorization: Bearer <token>` com um token do realm `kinetiq` do Keycloak
(como obter um está no README da raiz). Exemplo, com um token do `operator`:

```bash
curl -X POST http://localhost:8081/bikes/MB-2026-001/transitions \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"event": "SEND_TO_MAINTENANCE", "reason": "Battery draining 3x faster"}'
```

Respostas:

| Código | Quando |
|---|---|
| `200` | Transição feita. Devolve o novo estado e os próximos eventos permitidos. |
| `400` | Pedido mal formado (evento inexistente, campo em falta). |
| `401` | Sem token, ou token inválido/expirado. |
| `403` | A transição existe mas esse papel não a pode pedir (ex.: um técnico a retirar uma bicicleta `AVAILABLE`), ou o token não tem exatamente um papel do KinetiQ. |
| `404` | A bicicleta não está registada. |
| `409` | A transição não existe a partir do estado atual (devolve `allowedEvents`), ou a bicicleta mudou de estado ao mesmo tempo por outro pedido. |

## Autenticação (Keycloak, RNF08)

O serviço valida o JWT do Keycloak (issuer `http://localhost:8180/realms/kinetiq`). Quem pede deixa de vir
no corpo do pedido:

- **papel** = papel do realm no token (`realm_access.roles`): `RIDER`, `FLEET_OPERATOR`,
  `MAINTENANCE_TECHNICIAN`, `FLEET_ANALYST` ou `SYSTEM`. Cada utilizador tem exatamente um;
- **id** = `sub` do token (fica no histórico como `actorId`).

Quem pode ler:

| Endpoint | Papéis |
|---|---|
| `GET /bikes`, `GET /bikes/{bikeId}/transitions`, `GET /fleet/**`, `GET /zones/**`, `GET /alerts`, `GET /maintenance-tickets/**` | `FLEET_OPERATOR`, `MAINTENANCE_TECHNICIAN`, `FLEET_ANALYST`, `SYSTEM` (rider → 403) |
| `POST /alerts/{alertId}/acknowledge` | `FLEET_OPERATOR`, `MAINTENANCE_TECHNICIAN`, `SYSTEM` |
| `POST /bikes/{bikeId}/breakdown` | `RIDER` |
| `POST /maintenance-tickets`, `.../claim`, `.../resolve` | o serviço de manutenção verifica o papel (abrir: operador, técnico, sistema; aceitar e resolver: técnico) |
| `GET /bikes/{bikeId}/state`, `POST /bikes/{bikeId}/transitions` | todos; o que cada papel pode mudar é a tabela de transições acima |

Se o corpo ainda trouxer `actorRole`/`actorId`, são ignorados. `SYSTEM` é o papel da service account do
cliente `kinetiq-api`, usado pelos serviços internos com *client credentials*.

| Variável | Por omissão | Para quê |
|---|---|---|
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8180/realms/kinetiq` | issuer esperado nos tokens |
| `KEYCLOAK_JWK_SET_URI` | `http://localhost:8180/realms/kinetiq/protocol/openid-connect/certs` | chaves públicas; no compose é `http://keycloak:8080/...` |

## Tickets de manutenção e alertas (KIQ-69)

| Método | Caminho | Para quê |
|---|---|---|
| `GET` | `/alerts?status=open` | Alertas em aberto, com `handling`: `OPEN`, `ACKNOWLEDGED` ou `TICKET_OPEN` |
| `POST` | `/alerts/{alertId}/acknowledge` | Marcar um alerta como visto |
| `GET` | `/maintenance-tickets[?status=OPEN\|CLAIMED\|RESOLVED]` | Fila do técnico |
| `POST` | `/maintenance-tickets` | Abrir ticket (`bikeId`, `alertId` opcional, `reason`) |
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
mvn test                  # testes (não precisam de Docker, base de dados, Kafka nem Keycloak)
docker compose up -d      # na raiz do repositório: Postgres + Kafka + Keycloak
mvn spring-boot:run       # arranca em http://localhost:8081
```

Os testes cobrem:
- **Máquina de estados:** as 100 combinações possíveis (4 estados × 5 eventos × 5 papéis), comparadas com
  uma especificação escrita à parte. Também confirmam que `RETIRED` é final e que todos os estados são alcançáveis.
- **Serviço:** uma transição válida grava o estado, o histórico e o evento. Uma inválida ou sem permissão não altera nada.
- **API:** os códigos 200, 400, 401, 403, 404 e 409, com JWT simulado (`spring-security-test`) no formato
  do Keycloak. Inclui os critérios da KIQ-70: técnico a pedir `RETIRE` de uma bicicleta `AVAILABLE` → 403,
  operador → 200, e o papel no corpo é ignorado.

## Integração no repositório

- O tópico `fleet.events.status` é criado pelo `kafka-init` do `docker-compose.yml` da raiz.
- O contrato do evento está em `docs/schemas/bike-state-changed-schema.json`.
- A tabela `bikes` é criada aqui só com as colunas do ciclo de vida. O resto do modelo de dados (zonas,
  posições, alertas, tickets, viagens, event store) está em `V2__fleet_data_model.sql`, explicado em
  `docs/data-model.md`. Os endpoints de registo acrescentam as suas colunas numa migração `V3__...` e
  criam as bicicletas com `new Bike(bikeId, agora)`, que as põe em `AVAILABLE`.
- As 5 bicicletas de exemplo (`MB-2026-001` a `005`, as mesmas do simulador) estão no fim de
  `V1__bike_lifecycle.sql`. **Não apagar essas linhas:** a V1 já foi aplicada e o Flyway recusa-se a
  arrancar se uma migração aplicada mudar. Quando o registo estiver ligado, uma migração nova
  (`DELETE FROM bikes WHERE bike_id BETWEEN 'MB-2026-001' AND 'MB-2026-005'`, depois de apagar o que
  dependa delas) tira-as.
- O papel `FLEET_ANALYST` existe mas não pode pedir nenhuma transição: `GET /state` com um token de
  analista devolve `allowedEvents: []`.

## Correr em Docker

```bash
docker compose --profile app up -d --build fleet-management   # na raiz do repositório
docker compose logs -f fleet-management
```

O serviço fica no perfil `app` para o `docker compose up` normal continuar rápido (só a infraestrutura).

A 8081 é publicada no host (http://localhost:8081): como todos os pedidos precisam de token, já não é
preciso escondê-la.
