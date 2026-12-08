# KinetiQ · Web app (backoffice do operador e do técnico)

Frontend web do KinetiQ, feito a partir das mockups da equipa (`kinetiq-dashboard-mockups-a11y`).
React 19 + Vite 8 + React Router 7, em JavaScript. Ícones: `lucide-react`.

## Correr

Requisitos: Node.js 20.19+ ou 22.12+.

```bash
cd frontend/web
npm install
npm run dev        # http://localhost:5173
```

| Comando | Para quê |
|---|---|
| `npm run dev` | Servidor de desenvolvimento, recarrega ao gravar |
| `npm run build` | Gera a versão final em `dist/` |
| `npm run preview` | Serve o `dist/` para testar a versão final |
| `npm run lint` | Verifica o código (oxlint) |

## Dados falsos vs. API real

Enquanto o backend não existe, todas as páginas usam dados falsos. A troca faz-se num só sítio:

```
página  →  src/services/*Service.js  →  dados falsos (src/data/mock/)
                                     →  API real (fetch para /api/...)
```

- As páginas **nunca** importam `src/data/mock/` diretamente: pedem sempre os dados a `src/services/`.
- Os dados falsos seguem os esquemas de `docs/schemas/` (ex.: os alertas têm a forma do `FleetAlertEvent`).
- O campo `details` dos alertas aparece como título da linha, por isso deve ser curto (ex.: `Low battery (12%)`): a confirmar com o backend.
- Para mudar, copiar `.env.example` para `.env`:
  - `VITE_USE_MOCKS=false`: todas as áreas usam a API.
  - `VITE_REAL_API=bikes`: só essas áreas usam a API, o resto continua com dados falsos. Áreas
    (separadas por vírgulas): `overview`, `alerts`, `bikes`, `maintenance`, `users`, `reports`.
  - `VITE_DEV_ROLE=MAINTENANCE_TECHNICIAN`: entra como o técnico Tiago Ferreira em vez da operadora Rita Almeida (só em desenvolvimento, até haver login com o Keycloak).
- Em desenvolvimento, o Vite reencaminha `/api/...` para `API_PROXY_TARGET` (por omissão
  `http://localhost:8081`, o Fleet Management; mais tarde a API Gateway). O browser fala sempre com a
  mesma origem, por isso não há problemas de CORS.

### Testar a página Bikes com o backend real

1. Na raiz: `docker compose up -d` (Postgres e Kafka).
2. Em `backend/fleet-management`: `mvn spring-boot:run` (fica em `localhost:8081`). Em Docker a porta 8081
   não é publicada no host, por isso o proxy do Vite não lhe chega.
3. Em `frontend/web/.env`: `VITE_REAL_API=bikes` (ou `bikes,maintenance,alerts`, para testar também os
   tickets e os alertas), e depois `npm run dev`. Com `VITE_DEV_ROLE=MAINTENANCE_TECHNICIAN` entra-se como técnico.

A base de dados começa com as bicicletas `MB-2026-001` a `MB-2026-005` (migração V1), todas `AVAILABLE` e
ainda sem bateria, posição nem zona (a lista mostra "—"). A lista, o detalhe (`/bikes/MB-2026-001`), o
histórico e as transições, e os tickets (criar, claim e resolve) foram testados com o Fleet Management a correr.

### Endpoints que o frontend espera (a confirmar com o backend)

| Página | Endpoint | Dados | Origem no backend |
|---|---|---|---|
| Overview | `GET /fleet/summary` | Nome da frota, bicicletas registadas, contagem por estado | Vista `v_fleet_state_counts` |
| Overview | `GET /fleet/kpis` | Viagens ativas, duração média | A definir |
| Overview | `GET /fleet/usage/hourly` | Bicicletas em uso por hora | InfluxDB (`bike_telemetry_hourly`) |
| Overview | `GET /zones`, `GET /zones/stats` | Zonas (código + nome) e bicicletas por zona e estado | Tabela `zones` |
| Overview | `GET /alerts?status=open` | Alertas abertos (`FleetAlertEvent` + `handling`) | Tabela `alerts`; `handling` derivado de `acknowledged_at` e de `maintenance_tickets.alert_id` |
| Overview | `POST /alerts/{alertId}/acknowledge` | Marcar um alerta como visto (fica no histórico) | `alerts.acknowledged_at` |
| Overview, Bikes | `POST /maintenance-tickets` | Criar ticket (`alertId`, `bikeId`, `reason`): a partir de um alerta no Overview, ou com "Send to maintenance" na página Bikes (`alertId` a `null`) | ✅ Já existe (PR #15). Bicicleta `AVAILABLE`: faz internamente a transição `SEND_TO_MAINTENANCE`; `IN_USE`: continua em uso e vai para manutenção no `END_TRIP`; `IN_MAINTENANCE`: fica como está |
| Bikes | `GET /bikes` | Lista com `bikeId`, `state`, `stateChangedAt`, `batteryLevel`, `zoneCode`, `zoneName`, `openTickets` (pesquisa e filtros feitos no browser) | ✅ Já existe (Fleet Management). Vista `v_bike_overview` |
| Bikes | `GET /bikes/{id}/state?role=` | Estado atual e eventos permitidos para o papel | ✅ Já existe (Fleet Management, PR #4) |
| Bikes | `POST /bikes/{id}/transitions` | Pedir uma mudança de estado | ✅ Já existe (PR #4) |
| Bikes | `GET /bikes/{id}/transitions` | Histórico de estados | ✅ Já existe (PR #4) |
| Live map | `GET /bikes`, `GET /zones` | Os mesmos da página Bikes, mais `latitude`/`longitude`; as zonas com a geometria (`bounds` no mock) | Vista `v_bike_overview` (já tem a posição); tabela `zones` |
| Maintenance | `GET /maintenance-tickets` | Todos os tickets (`code`, `bikeId`, `source`, `severity`, `title`, `status`, `assignedTo`, `resolutionNotes`...) | ✅ Já existe (PR #15). O nome do técnico (`assignedToName`) fica a `null` até vir do Keycloak |
| Maintenance | `POST /maintenance-tickets/{id}/claim` | O técnico aceita um ticket `OPEN` (`actorRole`, `actorId`) | ✅ Já existe (PR #15). 409 se outro técnico o aceitou primeiro |
| Maintenance | `POST /maintenance-tickets/{id}/resolve` | O técnico que o aceitou resolve-o: `REPAIRED` ou `RETIRED`, com notas (até 2000 caracteres) | ✅ Já existe (PR #15). `REPAIRED`: `COMPLETE_REPAIR` se a bicicleta não tiver outro ticket por resolver; `RETIRED`: `RETIRE` (409 com a bicicleta em uso) |
| Users & modules | `GET /users`, `GET /modules` | Utilizadores (papel, departamento, estado) e módulos da frota (ligado, quem os vê) | Keycloak + a definir |
| Reports | `GET /reports/monthly` | KPIs do mês, viagens por dia e hora, CO₂ por departamento, padrões ML | A definir (InfluxDB, `trips.co2_saved_g`, módulo ML) |

Erros: 403 (o papel não pode fazer a transição) e 409 (a bicicleta mudou de estado entretanto) são
mostrados ao utilizador com uma mensagem clara.

### Papéis

O utilizador está simulado em `src/services/session.js` (Fleet Operator) até o Keycloak estar ligado.
O que cada papel pode fazer está em `src/data/permissions.js` (RNF08, a confirmar). Na página Bikes, os
botões de transição vêm do `allowedEvents` que a API devolve para o papel, por isso nunca aparece uma
ação que a máquina de estados recuse. "Send to maintenance" cria um ticket. "Complete repair" não aparece:
a reparação faz-se resolvendo o ticket na página Maintenance (o histórico continua a mostrar o evento).

## Estrutura

```
src/
├── main.jsx, App.jsx     arranque e rotas (uma por mockup)
├── layouts/              barra de topo e navegação
├── pages/                uma página por rota
├── components/           componentes reutilizáveis (Card, StatCard, StateBadge, ConfirmDialog,
│                         DraftNotice, UnavailableAction, ScrollRegion...)
│   ├── overview/         secções do Overview
│   ├── bikes/            lista, filtros, detalhe, histórico e ações das bicicletas
│   ├── maintenance/      cartão de ticket
│   ├── liveMap/          desenho esquemático do mapa e legenda
│   └── reports/          heatmap de utilização
├── services/             origem dos dados (mocks ou API) e proxy por área
├── hooks/                useAsync (loading / erro / recarregar)
├── data/                 constantes (estados, eventos, papéis, menu) e mock/ (dados falsos)
├── utils/                formatação e mensagens de erro
└── styles/               tokens, estilos globais, tabelas e campos de formulário
```

## Estado das páginas

As páginas **Draft** já se podem navegar, mas usam só dados falsos, são só de leitura e mostram o aviso
"Draft · sample data" (`DraftNotice`). Os botões que ainda não fazem nada aparecem desativados com
"Not available yet" (`UnavailableAction`). Os mocks usam os mesmos IDs em todas as páginas (bicicletas
`MB-2026-xxx`, zonas, técnicos `tech-01`/`tech-02`), e cada ID de bicicleta abre `/bikes/<id>`.

| Rota | Página | Estado |
|---|---|---|
| `/` | Overview | ✅ Igual à mockup, com dados falsos |
| `/live-map` | Live map | 📝 Draft. Desenho esquemático (sem biblioteca de mapas, ainda por escolher) + lista alternativa (RNF06); filtro de zona (`?zone=`); `?bike=<id>` destaca a bicicleta |
| `/bikes`, `/bikes/:bikeId` | Bikes | ✅ Lista com pesquisa e filtros no URL; detalhe com estado, histórico e transições permitidas pelo papel (com confirmação) |
| `/maintenance` | Maintenance | ✅ Fila de tickets Open / Claimed / Resolved com filtro por origem. O técnico faz claim dos tickets abertos e resolve os seus (Repaired / Retired, com notas), com confirmação; os outros papéis só veem o quadro. Falta: atribuir a outro técnico e o detalhe do ticket |
| `/reports` | Reports | 📝 Draft. KPIs do mês, incluindo o **CO₂ poupado pela frota** (RF13, RF18, o mesmo valor e mês do mock do Overview), heatmap, CO₂ por departamento, padrões ML. Falta: filtros de período/hub/departamento e exportações |
| `/users-modules` | Users & modules | 📝 Draft. Utilizadores com papel e filtro por papel; módulos ligados/desligados. Falta: convidar, editar e ligar/desligar módulos |

## Acessibilidade

As mockups já tinham correções WCAG 2.2 AA (`a11y.css`). Foram mantidas na conversão, por exemplo:
foco visível, link "Skip to content", contraste das bordas dos campos e dos cabeçalhos das tabelas,
alvos de pelo menos 24×24 px, estados nunca indicados só por cor, e gráficos com uma tabela
equivalente para leitores de ecrã (RNF06).
