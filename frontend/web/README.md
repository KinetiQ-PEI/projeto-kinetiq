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
  - Só com dados falsos (`VITE_USE_MOCKS=true` e `VITE_REAL_API` vazio) não há login: entra-se com um
    utilizador falso e não é preciso o Docker. `VITE_DEV_ROLE=MAINTENANCE_TECHNICIAN` entra como o técnico
    Tiago Ferreira em vez da operadora Rita Almeida. Com qualquer área na API, o login é feito no Keycloak
    (ver [Login](#login-keycloak)) e o `VITE_DEV_ROLE` é ignorado.
- Em desenvolvimento, o Vite reencaminha `/api/...` para `API_PROXY_TARGET` (por omissão
  `http://localhost:8080`, a API Gateway, que tira o `/api` e passa o pedido ao Fleet Management). O browser
  fala sempre com a mesma origem, por isso não há problemas de CORS. Para chamar o Fleet Management
  diretamente, sem o gateway: `API_PROXY_TARGET=http://localhost:8081` e `API_PROXY_STRIP_API=true`.

## Login (Keycloak)

O login é feito na página do Keycloak (realm `kinetiq`, cliente público `kinetiq-web`, Authorization Code +
PKCE S256). Não há página de login nossa. O `keycloak-js` é inicializado antes de a app montar
(`src/main.jsx`, `src/services/auth.js`): sem sessão, o browser vai para o Keycloak e volta à mesma página.

- O utilizador (`src/services/session.js`) vem do token: `id` = `sub`, nome = `given_name` + `family_name`,
  papel = o único papel do KinetiQ em `realm_access.roles`. O resto da app usa o `currentUser` e o `can()`.
- `src/services/http.js` envia `Authorization: Bearer <token>` em todos os pedidos e renova-o antes de cada
  um quando faltam menos de 30 s (dura 15 min). Um 401 leva de volta ao login.
- Quem faz o pedido (papel e id) sai do token: os corpos dos pedidos já não levam `actorRole` nem `actorId`.
- Um rider, ou um token sem papel do KinetiQ (ou com mais de um), vê "No access to the dashboard", com
  "Sign out", em vez das páginas.
- O menu do utilizador (canto superior direito) mostra o nome e o papel e tem "Sign out", que termina a
  sessão no Keycloak.

Configuração no `.env` (valores por omissão em `.env.example`): `VITE_KEYCLOAK_URL`
(`http://localhost:8180`), `VITE_KEYCLOAK_REALM` (`kinetiq`) e `VITE_KEYCLOAK_CLIENT_ID` (`kinetiq-web`).
A app tem de correr em `http://localhost:5173`: o cliente `kinetiq-web` só aceita esse endereço no redirect e
no logout, por isso o login não funciona com `npm run preview` (porta 4173).

Utilizadores de teste do realm (password = username, ver `infra/keycloak/kinetiq-realm.json`):

| Utilizador | Papel | O que vê |
|---|---|---|
| `operator` | Fleet operator | Todas as páginas; reconhece alertas, cria tickets e faz transições |
| `technician` | Technician | Todas as páginas; faz claim e resolve dos tickets |
| `analyst` | Fleet analyst | Todas as páginas, só de leitura |
| `rider` | Rider | "No access to the dashboard" (os riders usam a app mobile) |

Para mudar de utilizador: menu do utilizador → **Sign out**, e entrar com outro na página do Keycloak.

### Testar com o backend real

1. Na raiz: `docker compose --profile app up -d --build api-gateway` (arranca também o Fleet Management,
   o Postgres, o Kafka e o Keycloak; a API Gateway fica em `localhost:8080`, o Fleet Management em
   `localhost:8081` e o Keycloak em `localhost:8180`).
2. Em `frontend/web/.env`: `VITE_REAL_API=overview,bikes,maintenance,alerts` (ou só algumas áreas), e depois
   `npm run dev`.
3. Abrir http://localhost:5173 e entrar com um dos utilizadores de teste acima.

A base de dados começa com as bicicletas `MB-2026-001` a `MB-2026-005` (migração V1), todas `AVAILABLE` e
ainda sem bateria, posição nem zona (a lista mostra "—"). A lista, o detalhe (`/bikes/MB-2026-001`), o
histórico e as transições, e os tickets (criar, claim e resolve) foram testados com o Fleet Management a correr.

**Overview na API** (`overview`): o resumo da frota, os KPIs, as zonas e as bicicletas por zona vêm do Fleet
Management (pacote `overview`, KIQ-50), e os alertas da área `alerts`. Com `overview` na API, o Live map também
lê as zonas de `GET /zones`. Diferenças para os dados falsos:

- `avgTripMinutes` vem a `null` quando nenhuma viagem terminou nos últimos 7 dias: o cartão mostra "—".
- `GET /zones/stats` também traz as zonas proibidas (ex.: `CONSTRUCTION_SITE`), por isso aparecem na tabela
  "Zones" com "All zones". O filtro de zona continua a mostrar só os hubs (`kind` = `HUB`).
- As bicicletas por zona vêm de `bike_positions`: sem posições gravadas, a tabela mostra tudo a 0.
- Os alertas podem vir com `zoneId` a `null` (a linha não mostra zona).

A utilização por hora e os turnos ainda não têm endpoint (`/fleet/usage/hourly`, `/fleet/shifts`): usam sempre
dados falsos, mesmo com `overview` na API, e a página diz "Sample data" no gráfico e no filtro "Shift".

Cada cartão do Overview carrega e falha à parte: se um pedido falha, só esse cartão mostra o erro (com o código
HTTP) e um botão "Retry", e o resto da página continua a funcionar. Se uma atualização automática (de 30 em
30 s) falhar, o cartão mantém os últimos dados e avisa que não os conseguiu atualizar.

**Live map na API** (`bikes` para as posições, `overview` para as zonas):

- Uma posição com mais de 60 s (`positionAt`) aparece com o marcador só com contorno e "Last seen N min ago" na
  lista e no cartão "Located bike". Sem posição válida, a bicicleta não é desenhada, mas aparece na lista e no cartão
  com "No position". Válida = latitude e longitude numéricas, dentro de [-90, 90] e [-180, 180], e diferente de 0,0
  (o que um GPS envia antes de ter sinal).
- As bicicletas `RETIRED` não aparecem no mapa nem na lista desta página (continuam na página Bikes).
- As zonas são desenhadas com o retângulo (`bounds`), não com o polígono da tabela `zones`. O mapa mostra a área
  das zonas: uma posição válida fora dela não é desenhada e aparece na lista com "Outside the map area".
- Enquanto `GET /zones` carrega pela primeira vez, o mapa mostra "Loading the map…" (a lista já aparece). Se falhar,
  o filtro de zona mostra o erro com "Retry" e o mapa ajusta-se às bicicletas com posição válida, sem contar as que
  estão a mais de 50 km da mediana da frota (ex.: uma bicicleta esquecida noutra cidade), que ficam na lista com
  "Outside the map area".
- Nos dados falsos, as bicicletas em uso mexem-se um pouco a cada pedido, a `MB-2026-061` tem uma posição antiga, a
  `MB-2026-110` não tem posição e a `MB-2026-120` está em 0,0 (aparece com "No position").

### Endpoints que o frontend espera (a confirmar com o backend)

| Página | Endpoint | Dados | Origem no backend |
|---|---|---|---|
| Overview | `GET /fleet/summary` | Nome da frota, bicicletas registadas, contagem por estado | ✅ Já existe (KIQ-50). Vista `v_fleet_state_counts` |
| Overview | `GET /fleet/kpis` | Viagens ativas, diferença para há 24 h, duração média (`null` sem viagens terminadas em 7 dias) | ✅ Já existe (KIQ-50). Tabela `trips` |
| Overview | `GET /fleet/usage/hourly` | Bicicletas em uso por hora | Ainda não existe (dados falsos com aviso). InfluxDB (`bike_telemetry_hourly`) |
| Overview | `GET /fleet/shifts` | Opções do filtro de turno | Ainda não existe (dados falsos com aviso) |
| Overview | `GET /zones`, `GET /zones/stats` | Zonas (código, nome, `kind`, `bounds`) e bicicletas por zona e estado (hubs e zonas proibidas) | ✅ Já existe (KIQ-50). Tabelas `zones` e `bike_positions` |
| Overview | `GET /alerts?status=open` | Alertas abertos (`FleetAlertEvent` + `handling`) | ✅ Já existe (PR #15). Tabela `alerts`; `handling` derivado de `acknowledged_at` e de `maintenance_tickets.alert_id` |
| Overview | `POST /alerts/{alertId}/acknowledge` | Marcar um alerta como visto (fica no histórico) | `alerts.acknowledged_at` |
| Overview, Bikes | `POST /maintenance-tickets` | Criar ticket (`alertId`, `bikeId`, `reason`): a partir de um alerta no Overview, ou com "Send to maintenance" na página Bikes (`alertId` a `null`) | ✅ Já existe (PR #15). Bicicleta `AVAILABLE`: faz internamente a transição `SEND_TO_MAINTENANCE`; `IN_USE`: continua em uso e vai para manutenção no `END_TRIP`; `IN_MAINTENANCE`: fica como está |
| Bikes | `GET /bikes` | Lista com `bikeId`, `state`, `stateChangedAt`, `batteryLevel`, `zoneCode`, `zoneName`, `openTickets` (pesquisa e filtros feitos no browser) | ✅ Já existe (Fleet Management). Vista `v_bike_overview` |
| Bikes | `GET /bikes/{id}/state` | Estado atual e eventos permitidos para o papel do token | ✅ Já existe (Fleet Management, PR #4) |
| Bikes | `POST /bikes/{id}/transitions` | Pedir uma mudança de estado | ✅ Já existe (PR #4) |
| Bikes | `GET /bikes/{id}/transitions` | Histórico de estados | ✅ Já existe (PR #4) |
| Live map | `GET /bikes`, `GET /zones` | Os mesmos da página Bikes, mais `latitude`, `longitude` e `positionAt` (última posição); as zonas com `bounds` (retângulo) | ✅ Já existe. Vista `v_bike_overview` (posição de `bike_positions`, gravada a partir da telemetria); tabela `zones`. Polling de 5 s |
| Maintenance | `GET /maintenance-tickets` | Todos os tickets (`code`, `bikeId`, `source`, `severity`, `title`, `status`, `assignedTo`, `resolutionNotes`...) | ✅ Já existe (PR #15). `assignedTo` é o `sub` do técnico; o nome (`assignedToName`) fica a `null` até vir do Keycloak, por isso o cartão mostra "you" (o próprio) ou "a technician" |
| Maintenance | `POST /maintenance-tickets/{id}/claim` | O técnico aceita um ticket `OPEN` (sem corpo: quem aceita vem do token) | ✅ Já existe (PR #15). 409 se outro técnico o aceitou primeiro |
| Maintenance | `POST /maintenance-tickets/{id}/resolve` | O técnico que o aceitou resolve-o: `REPAIRED` ou `RETIRED`, com notas (até 2000 caracteres) | ✅ Já existe (PR #15). `REPAIRED`: `COMPLETE_REPAIR` se a bicicleta não tiver outro ticket por resolver; `RETIRED`: `RETIRE` (409 com a bicicleta em uso) |
| Users & modules | `GET /users`, `GET /modules` | Utilizadores (papel, departamento, estado) e módulos da frota (ligado, quem os vê) | Keycloak + a definir |
| Reports | `GET /reports/monthly` | KPIs do mês, viagens por dia e hora, CO₂ por departamento, padrões ML | A definir (InfluxDB, `trips.co2_saved_g`, módulo ML) |

Erros: 403 (o papel não pode fazer a transição) e 409 (a bicicleta mudou de estado entretanto) são
mostrados ao utilizador com uma mensagem clara.

### Papéis

O utilizador vem do token do Keycloak (ou do `VITE_DEV_ROLE`, só com dados falsos), em
`src/services/session.js`. O que cada papel pode fazer está em `src/data/permissions.js` (RNF08, a confirmar). Na página Bikes, os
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
| `/` | Overview | ✅ Igual à mockup. Com `overview` e `alerts` na API: resumo, KPIs, zonas e alertas reais; utilização por hora e turnos ainda com dados de exemplo (com aviso). Cada cartão carrega e falha à parte |
| `/live-map` | Live map | ✅ Com `bikes` e `overview` na API: posições reais, atualizadas de 5 em 5 s (pára com o separador escondido) e indicador "Live" que fica âmbar sem dados novos (RNF04). Mapa esquemático (sem biblioteca de mapas, ainda por escolher) + lista alternativa (RNF06) com a coluna "Position"; filtro de zona (`?zone=`); `?bike=<id>` destaca a bicicleta. Bicicletas e zonas carregam e falham à parte |
| `/bikes`, `/bikes/:bikeId` | Bikes | ✅ Lista com pesquisa e filtros no URL; detalhe com estado, histórico e transições permitidas pelo papel (com confirmação) |
| `/maintenance` | Maintenance | ✅ Fila de tickets Open / Claimed / Resolved com filtro por origem. O técnico faz claim dos tickets abertos e resolve os seus (Repaired / Retired, com notas), com confirmação; os outros papéis só veem o quadro. Falta: atribuir a outro técnico e o detalhe do ticket |
| `/reports` | Reports | 📝 Draft. KPIs do mês, incluindo o **CO₂ poupado pela frota** (RF13, RF18, o mesmo valor e mês do mock do Overview), heatmap, CO₂ por departamento, padrões ML. Falta: filtros de período/hub/departamento e exportações |
| `/users-modules` | Users & modules | 📝 Draft. Utilizadores com papel e filtro por papel; módulos ligados/desligados. Falta: convidar, editar e ligar/desligar módulos |

## Acessibilidade

As mockups já tinham correções WCAG 2.2 AA (`a11y.css`). Foram mantidas na conversão, por exemplo:
foco visível, link "Skip to content", contraste das bordas dos campos e dos cabeçalhos das tabelas,
alvos de pelo menos 24×24 px, estados nunca indicados só por cor, e gráficos com uma tabela
equivalente para leitores de ecrã (RNF06).
