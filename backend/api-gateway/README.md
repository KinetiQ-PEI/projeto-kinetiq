# API Gateway (KIQ-73)

Ponto de entrada único dos clientes (dashboard web e app) em `http://localhost:8080`. Os clientes chamam
sempre `/api/...`; o gateway valida o token do Keycloak, tira o prefixo `/api` e passa o pedido ao serviço.

| Pedido do cliente | Vai para |
|---|---|
| `/api/**` | Fleet Management (`/api/bikes` → `fleet-management:8081/bikes`) |
| `/actuator/health` | o próprio gateway (público, para o healthcheck) |
| qualquer outro caminho | recusado (403) |

Um serviço novo (analítica, CO₂) entra com uma rota mais específica em
[`GatewayRoutes`](src/main/java/pt/ua/kinetiq/gateway/GatewayRoutes.java), antes da do Fleet Management
(ex.: `/api/analytics/**`).

## Segurança

- Sem token, ou com um token inválido ou expirado: **401**, e o pedido não chega aos serviços.
- Com token válido, o pedido segue com o mesmo `Authorization`. O gateway não verifica papéis: cada
  serviço volta a validar o token e aplica as suas regras por papel (ex.: o Fleet Management responde 403
  a um rider que peça a lista da frota).
- Sem CORS: o browser fala sempre com a mesma origem (em desenvolvimento o proxy do Vite, em produção o
  reverse proxy), e a app móvel não é um browser.

## Correr

Com Docker (arranca também o Fleet Management, o Postgres, o Kafka e o Keycloak):

```bash
docker compose --profile app up -d --build api-gateway
```

No host (com o Fleet Management em `localhost:8081` e o Keycloak em `localhost:8180`):

```bash
cd backend/api-gateway
mvn spring-boot:run
```

Experimentar (o token vem do Keycloak, ver o [README da raiz](../../README.md)):

```bash
curl -i http://localhost:8080/api/bikes                                   # 401: sem token
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/bikes    # o mesmo que GET :8081/bikes
```

## Configuração

| Variável | Por omissão | Para quê |
|---|---|---|
| `SERVER_PORT` | `8080` | porta do gateway |
| `FLEET_MANAGEMENT_URL` | `http://localhost:8081` | para onde vai `/api/**`; no compose é `http://fleet-management:8081` |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8180/realms/kinetiq` | issuer esperado nos tokens |
| `KEYCLOAK_JWK_SET_URI` | `http://localhost:8180/realms/kinetiq/protocol/openid-connect/certs` | chaves públicas; no compose é `http://keycloak:8080/...` |

## Testes

```bash
mvn test
```

O [`ApiGatewayTest`](src/test/java/pt/ua/kinetiq/gateway/ApiGatewayTest.java) arranca o gateway numa porta
aleatória à frente de um Fleet Management falso (um servidor HTTP do JDK) e verifica:

- 401 sem token ou com token inválido, sem chegar ao serviço;
- 403 fora de `/api`;
- `/api/bikes/...` chega ao serviço sem o `/api`, com a query, o corpo e o mesmo `Authorization`.

O token é simulado (o `ReactiveJwtDecoder` é substituído); as rotas e a cadeia de segurança são as reais.
Não precisa de Docker.
