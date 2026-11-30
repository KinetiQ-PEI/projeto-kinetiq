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
página  →  src/services/*Service.js  →  dados falsos (src/data/mock/)   se VITE_USE_MOCKS=true
                                     →  API Gateway (fetch)              se VITE_USE_MOCKS=false
```

- As páginas **nunca** importam `src/data/mock/` diretamente: pedem sempre os dados a `src/services/`.
- Os dados falsos seguem os esquemas de `docs/schemas/` (ex.: os alertas têm a forma do `FleetAlertEvent`).
- O campo `details` dos alertas aparece como título da linha, por isso deve ser curto (ex.: `Low battery (12%)`): a confirmar com o backend.
- Para mudar, copiar `.env.example` para `.env` e alterar `VITE_USE_MOCKS` / `VITE_API_BASE_URL`.

### Endpoints que o frontend espera (a confirmar com o backend)

| Página | Endpoint | Dados | Origem no backend |
|---|---|---|---|
| Overview | `GET /fleet/summary` | Nome da frota, bicicletas registadas, contagem por estado | Vista `v_fleet_state_counts` |
| Overview | `GET /fleet/kpis` | Viagens ativas, duração média | A definir |
| Overview | `GET /fleet/usage/hourly` | Bicicletas em uso por hora | InfluxDB (`bike_telemetry_hourly`) |
| Overview | `GET /zones`, `GET /zones/stats` | Zonas (código + nome) e bicicletas por zona e estado | Tabela `zones` |
| Overview | `GET /alerts?status=open` | Alertas abertos (`FleetAlertEvent` + `handling`) | Tabela `alerts`; `handling` derivado de `acknowledged_at` e de `maintenance_tickets.alert_id` |
| Overview | `POST /alerts/{alertId}/acknowledge` | Marcar um alerta como visto (fica no histórico) | `alerts.acknowledged_at` |
| Overview | `POST /maintenance-tickets` | Criar ticket a partir de um alerta (`alertId`, `bikeId`, `reason`) | Faz internamente a transição `SEND_TO_MAINTENANCE`, para o histórico e o evento no Kafka ficarem certos |
| Bikes | `GET /bikes` | Lista com estado, bateria, zona e tickets abertos | Vista `v_bike_overview` |
| Bikes | `GET /bikes/{id}/state?role=` | Estado atual e eventos permitidos para o papel | ✅ Já existe (Fleet Management, PR #4) |
| Bikes | `POST /bikes/{id}/transitions` | Pedir uma mudança de estado | ✅ Já existe (PR #4) |
| Bikes | `GET /bikes/{id}/transitions` | Histórico de estados | ✅ Já existe (PR #4) |

Erros: 403 (o papel não pode fazer a transição) e 409 (a bicicleta mudou de estado entretanto) são
mostrados ao utilizador com uma mensagem clara.

### Papéis

O utilizador está simulado em `src/services/session.js` (Fleet Operator) até o Keycloak estar ligado.
O que cada papel pode fazer está em `src/data/permissions.js` (RNF08, a confirmar).

## Estrutura

```
src/
├── main.jsx, App.jsx     arranque e rotas (uma por mockup)
├── layouts/              barra de topo e navegação
├── pages/                uma página por rota
├── components/           componentes reutilizáveis (Card, StatCard, SeverityBadge...)
│   └── overview/         secções do Overview
├── services/             origem dos dados (mocks ou API)
├── hooks/                useAsync (loading / erro / recarregar)
├── data/                 constantes (estados, alertas, menu) e mock/ (dados falsos)
├── utils/                formatação (percentagens, "há X min")
└── styles/               tokens (cores, fontes) e estilos globais
```

## Estado das páginas

| Rota | Página | Estado |
|---|---|---|
| `/` | Overview | ✅ Igual à mockup, com dados falsos |
| `/live-map` | Live map | Por fazer (já recebe `?bike=`) |
| `/bikes`, `/bikes/:bikeId` | Bikes | Por fazer (já recebe o filtro `?state=` e o ID) |
| `/maintenance` | Maintenance | Por fazer |
| `/reports` | Reports | Por fazer. **Deve mostrar o CO₂ poupado** (RF13, RF18), que saiu do Overview |
| `/users-modules` | Users & modules | Por fazer |

## Acessibilidade

As mockups já tinham correções WCAG 2.2 AA (`a11y.css`). Foram mantidas na conversão, por exemplo:
foco visível, link "Skip to content", contraste das bordas dos campos e dos cabeçalhos das tabelas,
alvos de pelo menos 24×24 px, estados nunca indicados só por cor, e gráficos com uma tabela
equivalente para leitores de ecrã (RNF06).
