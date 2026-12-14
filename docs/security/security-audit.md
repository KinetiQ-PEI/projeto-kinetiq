# Auditoria de segurança - Controlo de acessos

| Rota | Papel/token | Esperado | Observado | Evidência |
| --- | --- | --- | --- | --- |
| Fleet `GET /bikes` | Sem token | 401 | 401 | `BikeOverviewControllerTest` |
| Fleet `GET /bikes` | `RIDER` | 403 | 403 | `BikeOverviewControllerTest` |
| Fleet `GET /bikes` | `FLEET_OPERATOR` | 200 | 200 | `BikeOverviewControllerTest` |
| Fleet `GET /bikes` | `RIDER` + `FLEET_OPERATOR` | 403 | 200 antes; 403 após correção | Novo teste de regressão; o conversor de papéis não atribui authorities a um token ambíguo |
| Fleet `GET /alerts` | Sem token / `RIDER` | 401 / 403 | 401 / 403 | `MaintenanceControllerTest` |
| Fleet `POST /bikes/{id}/breakdown` | `RIDER` / `FLEET_OPERATOR` | 201 / 403 | 201 / 403 | `MaintenanceControllerTest` |
| Gateway `GET /api/bikes` | Sem token / token inválido | 401 / 401 | 401 / 401 | `ApiGatewayTest` |
| Gateway `GET /bikes` | Token válido, fora de `/api/**` | 403 | 403 | `ApiGatewayTest` |
| Gateway `GET /api/alerts` | `RIDER`, serviço devolve 403 | 403 | 403 | Novo teste de propagação de 403 com serviço simulado |

Verificação local: Fleet Management **219 testes unitários/de controlador** e **25 testes de integração** com PostgreSQL/PostGIS via Testcontainers (`mvn verify`); Gateway **7 testes**; Telemetry Processing **72 testes**. Todos terminaram com 0 falhas, 0 erros e 0 testes ignorados. Os testes do Gateway simulam a validação do JWT e o serviço de destino.

Foi também executada uma verificação HTTP real com PostgreSQL e Keycloak do Compose, Gateway na porta local 18080 e Fleet Management na 18081. Foram usados os utilizadores de desenvolvimento do realm importado; nenhum token foi guardado no repositório.

| Endpoint | Papel/token | Esperado | Observado | Estado |
| --- | --- | --- | --- | --- |
| Gateway `GET /api/bikes` | Sem token | 401 | 401 | OK |
| Gateway `GET /api/bikes` | Token inválido | 401 | 401 | OK |
| Gateway `GET /api/bikes` | `RIDER` | 403 | 403 | OK |
| Gateway `GET /api/bikes` | `FLEET_OPERATOR` | 200 | 200 | OK |
| Gateway `GET /api/bikes` | `ANALYST` | 200 | 200 | OK |
| Gateway `GET /api/alerts` | `RIDER` | 403 | 403 | OK |
| Gateway `GET /api/alerts` | `FLEET_OPERATOR` | 200 | 200 | OK |
| Gateway `GET /bikes` | `FLEET_OPERATOR`, fora de `/api/**` | 403 | 403 | OK |

Este teste cobriu tokens assinados e emitidos pelo Keycloak real, a validação de JWT no Gateway e no Fleet Management, o encaminhamento `/api/**` e a propagação de 403. Não cobriu explicitamente token expirado, issuer adulterado, token com múltiplos papéis reais ou operações de escrita; os testes de controlador cobrem parte destas regras de acesso.


