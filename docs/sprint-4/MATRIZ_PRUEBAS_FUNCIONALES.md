# Matriz de Pruebas Funcionales y Seguridad — Sprint 4 (P3 Bloque 1)

Fecha: 2026-12-03  
Rama: `feature/sprint-4-integral-testing` (base `43bfcb9`)  
Base de datos aislada verificada: PostgreSQL 15 (`scrum_block4_isolated_20261203`, puerto `55434`, `USE_LOCAL_STORE=false`, `scrum_task_db` detenido e intacto).

> **Nota de trazabilidad (SRS 2.0 provisional):** Los códigos `RF-*` y `RNF-*` indicados abajo corresponden a trazabilidad provisional interna del proyecto; la validación formal contra SRS 2.0 permanece en pendientes hasta cierre de Sprint 4.

---

## 1. Diferenciación explícita de niveles de prueba

| Nivel | Naturaleza | Almacenamiento / Entorno | Suites Java ejecutadas en P3 Bloque 1 | Resultado |
| :--- | :--- | :--- | :--- | :--- |
| **Integración HTTP + Seguridad real** | `@SpringBootTest` + `@AutoConfigureMockMvc` + `@Transactional` (Spring Security + JWT + JPA + Liquibase) | **PostgreSQL 15 real aislado** (`scrum_block4_isolated_20261203`) | `P3FunctionalSecurityPostgresTests` (2 métodos E2E) | **2/2 PASS** |
| **Integración SQL / Rendimiento real** | `@SpringBootTest` + Hibernate Statistics + `@Transactional` | **PostgreSQL 15 real aislado** (`scrum_block4_isolated_20261203`) | `P1Block4PostgresTests` (1 método) | **1/1 PASS** |
| **Integración Métricas (P1)** | `@SpringBootTest` + `@Transactional` | PostgreSQL 15 (`scrum_metrics_block3`, puerto `55433`, opt-in `METRICS_ISOLATED_TEST=block3`) | `MetricsPostgresTests` (4 métodos) | **Omitido en esta corrida** (verificado previamente en P1 `633c15e`) |
| **Unitarias / Mockito / Jackson** | Sin contenedor HTTP ni base de datos real | Mocks en memoria | `AiModuleTests` (6), `AuthSecurityTests` (12), `JwtSecurityTests` (7), `P1Block4PerformanceTests` (4), `P1CoherenceTests` (7), `P1ContractTests` (8), `ProjectAuthorizationTests` (16), `ScrumBackendApplicationTests` (6) | **66/66 PASS** |
| **Gateway P0 (Node/Express)** | `test/p0-security-gateway.test.ts` (5 pruebas) | Proxy HTTP sin JSON fallback (`USE_LOCAL_STORE=false`) | Ejecutado en P3 Bloque 2 | **5/5 PASS** |
| **Integración Gateway + Spring + PostgreSQL 15** | `test/e2e-full-integration.test.ts` (11) + `test/ai-copilot-integration.test.ts` (7) | PostgreSQL 15 real (`scrum_block4_isolated_20261203`) + `:8080` + `:3000` | Ejecutado en P3 Bloque 2 (`1` fallo condicional en AI proveedor externo `503` sin API key) | **17/18 PASS** |
| **E2E Navegador real (Microsoft Edge + `dist/`)** | `e2e-playwright/p3-e2e-integral.spec.ts` (6) + `p2-usability-a11y.spec.ts` (3) | PostgreSQL 15 real + Spring `:8080` + Gateway `--prod` `:3000` (`USE_LOCAL_STORE=false`) | Ejecutado en P3 Bloque 2 (`msedge` headless) | **9/9 PASS** |
| **Unitarias / Store simulado TS** | `test/*.test.ts` (lógica UI / store JSON) | Sin Spring ni PostgreSQL | Diferenciadas explícitamente de PostgreSQL real; no ejecutadas como evidencia de BD | Separado |

**Total corrida Maven + JaCoCo:** `69` pruebas ejecutadas (`66` unitarias/Mockito + `3` PostgreSQL 15 real), `0` fallos, `0` errores, `0` omitidas dentro del filtro ejecutado.

---

## 2. Matriz de trazabilidad funcional y de seguridad (Backend + PostgreSQL)

| ID | Dominio / Flujo | Trazabilidad SRS 2.0 (provisional) | Endpoints verificados | Escenarios cubiertos (positivos, negativos, RBAC) | Prueba(s) | Tipo | Estado |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **F-01** | Registro público y escalamiento de privilegios | RF-01, RNF-03 | `POST /api/v1/auth/register` | Registro ignora `role=ROLE_ADMINISTRADOR`, asigna `ROLE_USER`/`USER`, normaliza email | `P3FunctionalSecurityPostgresTests`, `AuthSecurityTests` | PostgreSQL HTTP + Unit | **PASS** |
| **F-02** | Autenticación JWT y credenciales inválidas | RF-01, RNF-03 | `POST /api/v1/auth/login`, `GET /api/v1/auth/me` | Login válido emite JWT; contraseña incorrecta -> `401`; acceso sin token -> `401` | `P3FunctionalSecurityPostgresTests` | PostgreSQL HTTP | **PASS** |
| **F-03** | JWT malformado, expirado y revocado (`logout`) | RNF-03 | `GET /api/v1/auth/me`, `POST /api/v1/auth/logout` | Token inválido -> `401`; token expirado -> `401`; tras `logout` (`204`) el mismo token -> `401` | `P3FunctionalSecurityPostgresTests`, `JwtSecurityTests` | PostgreSQL HTTP + Unit | **PASS** |
| **F-04** | Recuperación de contraseña segura | RF-16, RNF-03 | `POST /api/v1/auth/forgot-password` | Respuesta genérica `200` sin filtrar `resetToken` ni existencia de cuenta | `P3FunctionalSecurityPostgresTests`, `AuthSecurityTests` | PostgreSQL HTTP + Unit | **PASS** |
| **F-05** | CORS restrictivo | RNF-03 | `OPTIONS /api/v1/projects` | Origen confiable (`http://localhost:5173`) permitido; origen no confiable (`https://evil.example`) sin `Access-Control-Allow-Origin` | `P3FunctionalSecurityPostgresTests` | PostgreSQL HTTP | **PASS** |
| **F-06** | Gestión administrativa de usuarios | RF-02, RNF-03 | `POST /api/v1/users`, `GET /api/v1/users` | `ROLE_USER` recibe `403`; `ROLE_ADMINISTRADOR` crea (`201`); listado nunca expone `passwordHash` | `P3FunctionalSecurityPostgresTests` | PostgreSQL HTTP | **PASS** |
| **F-07** | Proyectos, membresías y aislamiento cruzado (IDOR) | RF-02, RF-03, RNF-03 | `POST /api/v1/projects`, `GET /api/v1/projects`, `GET /api/v1/projects/{id}/workspace`, `DELETE /api/v1/projects/{id}`, `POST /api/v1/projects/{id}/memberships` | `DEV` ve solo Proyecto A (no B); `GET workspace` de B -> `403`; `DELETE` proyecto como `DEV` -> `403`; asignación de roles PO/SM/DEV | `P3FunctionalSecurityPostgresTests`, `P1Block4PostgresTests`, `ProjectAuthorizationTests` | PostgreSQL HTTP + SQL + Unit | **PASS** |
| **F-08** | Épicas (CRUD y desvinculación segura) | RF-03 / HU #4 | `POST /api/v1/projects/{id}/epics`, `PATCH /api/v1/epics/{id}`, `DELETE /api/v1/epics/{id}` | Creación (`201`), edición (`200`), eliminación (`204`) preservando historia asociada con `epic = null` | `P3FunctionalSecurityPostgresTests` | PostgreSQL HTTP | **PASS** |
| **F-09** | Historias de usuario, Backlog y validación de entrada | RF-04 | `POST /api/v1/projects/{id}/stories`, `GET /api/v1/stories/project/{id}/product-backlog`, `GET /api/v1/stories/{id}`, `PATCH /api/v1/stories/{id}` | Título vacío -> `400` (`MethodArgumentNotValidException`); creación en Product Backlog; actualización `isCompleted=true` | `P3FunctionalSecurityPostgresTests`, `P1ContractTests` | PostgreSQL HTTP + Unit | **PASS** |
| **F-10** | Sprints (crear, iniciar, regla de único activo, cerrar, velocity) | RF-04, RF-07 | `POST /api/v1/projects/{id}/sprints`, `PATCH /api/v1/stories/{id}/sprint`, `POST /api/v1/sprints/{id}/start`, `POST /api/v1/sprints/{id}/close` | Inicio de segundo sprint activo rechazado (`4xx`); cierre calcula `plannedPoints=8`, `deliveredPoints=5` y snapshot histórico | `P3FunctionalSecurityPostgresTests`, `P1CoherenceTests` | PostgreSQL HTTP + Unit | **PASS** |
| **F-11** | Tareas, Kanban, eliminación y Mi Trabajo | RF-05 | `POST /api/v1/stories/{id}/tasks`, `PATCH /api/v1/tasks/{id}/kanban-status`, `DELETE /api/v1/tasks/{id}`, `GET /api/v1/users/me/tasks` | Transiciones `TODO -> IN_PROGRESS -> TESTING -> DONE`, eliminación (`200 {"ok":true}`), consulta asignada en `me/tasks` | `P3FunctionalSecurityPostgresTests` | PostgreSQL HTTP | **PASS** |
| **F-12** | Comentarios técnicos e impedimentos | RF-05, RF-06, HU #9, HU #12 | `POST /api/v1/tasks/{id}/comments`, `POST /api/v1/tasks/{id}/impediments`, `PATCH /api/v1/impediments/{id}/resolve` | Comentario (`201`); impedimento creado por `DEV`; `DEV` intentando resolver -> `403`; `SM` resuelve -> `200 RESOLVED` | `P3FunctionalSecurityPostgresTests` | PostgreSQL HTTP | **PASS** |
| **F-13** | Notificaciones y métricas reales de workspace | RF-15, RF-07 | `GET /api/v1/notifications`, `POST /api/v1/notifications/read`, `GET /api/v1/projects/{id}/workspace` | Asignación genera notificación; lectura marcada (`success=true`); `workspace.metrics[0]` refleja snapshot real | `P3FunctionalSecurityPostgresTests`, `P1ContractTests` | PostgreSQL HTTP + Unit | **PASS** |
| **F-14** | Bitácora de auditoría inmutable | RNF-06 | `GET /api/v1/audit-logs` | `DEV` -> `403`; `SM` -> `200` con eventos registrados | `P3FunctionalSecurityPostgresTests` | PostgreSQL HTTP | **PASS** |

---

## 3. Cobertura Java medida (JaCoCo 0.8.12)

Comando ejecutado contra la suite de 69 pruebas (con `scrum_block4_isolated_20261203` activo):

```powershell
.\mvnw.cmd "-Dmaven.repo.local=C:/Users/julia/.m2/repository" org.jacoco:jacoco-maven-plugin:0.8.12:prepare-agent test "-Dtest=P3FunctionalSecurityPostgresTests,P1Block4PostgresTests,AuthSecurityTests,JwtSecurityTests,ProjectAuthorizationTests,P1ContractTests,P1CoherenceTests,AiModuleTests,P1Block4PerformanceTests,ScrumBackendApplicationTests" org.jacoco:jacoco-maven-plugin:0.8.12:report
```

Fuente: `backend/target/site/jacoco/jacoco.csv` (**185 clases analizadas**):

| Métrica global | Cubierto / Total | Porcentaje |
| :--- | :--- | :--- |
| **Líneas** | `2135 / 4483` | **47.62 %** |
| **Instrucciones** | `14393 / 33670` | **42.75 %** |
| **Ramas** | `704 / 2846` | **24.74 %** |
| **Métodos** | `1226 / 2330` | **52.62 %** |

Desglose por paquetes principales:
- `com.sena.scrum.config`: **97.22 %** líneas (`70/72`)
- `com.sena.scrum.model.entity`: **91.43 %** líneas (`160/175`)
- `com.sena.scrum.model.dto`: **81.89 %** líneas (`312/381`)
- `com.sena.scrum.service`: **81.30 %** líneas (`1039/1278`)
- `com.sena.scrum.security`: **77.78 %** líneas (`63/81`)
- `com.sena.scrum.controller`: **64.02 %** líneas (`121/189`)
- `com.sena.scrum.exception`: **52.63 %** líneas (`40/76`)
- `com.sena.scrum.ai.*`: cobertura baja en esta corrida (`0.83 %`–`13.87 %` en `ai.controller`/`ai.service`/`ai.provider`) porque las rutas de proveedor IA externo no se invocan contra API real en pruebas aisladas.

---

## 4. Cierre de entorno

- Contenedor `scrum_block4_isolated_20261203` detenido al finalizar; `docker ps` vacío.
- `scrum_task_db` intacto y detenido durante toda la ejecución.
- No se modificó `pom.xml`, ni el esquema de BD, ni reglas de seguridad P0.

---

## 5. P3 Bloque 2 — Pruebas E2E Integrales en Navegador Real y Gateway (2026-12-03)

Entorno verificado: `scrum_block4_isolated_20261203` (`PostgreSQL 15`, `:55434`) + Spring Boot (`:8080`) + Gateway `--prod` sirviendo `dist/` (`:3000`, `USE_LOCAL_STORE=false`), ejecutado con Playwright `channel: 'msedge'`.

### 5.1 Matriz de casos E2E en navegador real (`e2e-playwright/p3-e2e-integral.spec.ts`)

| ID | Funcionalidad evaluada | Rol utilizado | Resultado esperado | Resultado obtenido | Estado | Evidencia (`.p0-verification/p3-block2-screenshots/`) |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **E2E-01** | Rutas privadas (`/dashboard` -> `/login`), login inválido, login válido, sesión expirada (`agile_velocity_jwt` inválido) y cierre de sesión | Público / `ADMIN` | Bloqueo sin sesión, alerta de error en credenciales inválidas, expulsión a `/login` al invalidar JWT y tras `Cerrar sesión` | Comportamiento exacto en Edge (`2.6s`) | **Aprobado** | `01-auth-invalid.png`, `02-auth-dashboard.png` |
| **E2E-02** | Registro administrativo de usuario, creación de proyecto, asignación de miembros (`PO`, `SM`, `DEV`) y estado vacío de Métricas | `ADMIN` | Usuario y proyecto persistidos en PostgreSQL; miembros visibles en equipo; estado vacío en `/metrics` sin sprints | Persistido y verificado (`8.1s`) | **Aprobado** | `03-admin-project-created.png`, `04-metrics-empty-state.png` |
| **E2E-03** | Backlog: creación de Épica, validación de formulario vacío en Historia, creación de historia con Épica y 5 Story Points | `PRODUCT_OWNER` | Validación impide envío vacío; épica e historia creadas en Backlog | Persistido y visible (`8.3s`) | **Aprobado** | `05-backlog-epics-stories.png` |
| **E2E-04** | Sprints y Kanban: crear sprint, asignar historia, iniciar sprint, crear tareas, cancelar/confirmar eliminación, drag-and-drop real, teclado (`Enter`/`Escape`), bloqueo por impedimento y resolución por SM, comentario | `SCRUM_MASTER` | Flujo completo sin errores; impedimento bloquea cierre a `DONE` hasta resolverse; eliminación cancelable y confirmable | Detectado y corregido bug real de solapamiento de badge `Bloqueada` en `KanbanView.tsx`; tras rebuild `dist/`, **PASS** (`8.6s`) | **Aprobado** | `06-kanban-board.png`, `07-kanban-impediment-blocked.png` |
| **E2E-05** | Cierre de Sprint, Métricas reales (`/metrics`), Mi Trabajo (`/my-work`) y Bitácora de Auditoría (`AuditLogModal`) | `SCRUM_MASTER` | Cierre exitoso, métricas reales renderizadas, vistas colaborativas y auditoría accesibles | Verificado (`6.6s`) | **Aprobado** | `08-metrics-real-data.png`, `09-audit-log.png` |
| **E2E-06** | Seguridad RBAC en UI y backend | `DEVELOPER` | Ocultamiento de botones `Registrar usuario` y `Abrir registro de auditoría`; `GET /api/v1/audit-logs` responde `403` | Verificado (`1.5s`) | **Aprobado** | Traza Playwright (`6/6 passed`) |

### 5.2 Regresión P2 en navegador real (`e2e-playwright/p2-usability-a11y.spec.ts`)

- **3/3 PASS** en Microsoft Edge (`5` viewports responsive, teclado/focus trap/restauración, auditoría `axe-core` sin violaciones críticas; se conservan los hallazgos residuales conocidos de P2 documentados en `ESTADO_SPRINT_4.md`).

### 5.3 Pruebas Gateway y TypeScript (sin fallback JSON)

- `node --import tsx --test test/p0-security-gateway.test.ts`: **5/5 PASS** (rechaza `USE_LOCAL_STORE=true` en `--prod`, rechaza upstream inseguros, acota multipart, devuelve `503` sin invocar JSON fallback cuando Spring cae).
- `node --import tsx --test test/e2e-full-integration.test.ts`: **11/11 PASS** contra Spring Boot `:8080` + Gateway `:3000` + PostgreSQL 15 aislado.
- `node --import tsx --test test/ai-copilot-integration.test.ts`: **6/7 PASS**, **1 FAIL** en prueba `7. Proveedor Real (condicional)` (`503 !== 200`) debido a que el entorno aislado no configura API key externa de proveedor IA (`GEMINI_API_KEY`/`OPENAI_API_KEY`/`GROQ_API_KEY`); aserción conservada intacta.
- `npm.cmd run lint` (`tsc --noEmit`): **PASS**; `npm.cmd run build` (`vite build`): **PASS** (`437 ms`).

### 5.4 Corrección aplicada durante P3 Bloque 2

- **`src/components/KanbanView.tsx` (líneas 130–131)**: en tarjetas Kanban con badge `Bloqueada` activo (`hasActiveImpediment`), la fila de cabecera sin salto de línea desbordaba e interceptaba eventos de puntero sobre el botón `Gestionar impedimentos`. Se añadió `items-start` y `flex-wrap` al contenedor izquierdo (`flex items-center flex-wrap gap-1.5 min-w-0`), eliminando el solapamiento sin alterar el diseño ni reglas de negocio.

---

## 6. P3 Bloque 3 — Inteligencia Artificial (Ollama), Rendimiento y Estabilidad (2026-12-03)

Detalle completo en [INFORME_PRUEBAS_IA_RENDIMIENTO.md](INFORME_PRUEBAS_IA_RENDIMIENTO.md).

- **Causa raíz resuelta (`503 !== 200` en `test/ai-copilot-integration.test.ts`, prueba 7)**: `ollama serve` no estaba activo durante Bloque 2 mientras `isConfigured()` reportaba `true`. Con `ollama serve` activo (`qwen2.5:3b` y `qwen3:4b`) y `AI_PROVIDER=ollama` / `OLLAMA_ENABLED=true`, `test/ai-copilot-integration.test.ts` pasó **7/7 PASS** sin alterar aserciones.
- **Corrección de autorización (`backend/src/main/java/com/sena/scrum/ai/controller/AiController.java`)**: `POST /api/v1/ai/assist/tasks` actualizado de `@PreAuthorize("hasAnyRole(...)")` a `@PreAuthorize("isAuthenticated()")` (alineado con `/api/v1/ai/generate-story`), manteniendo la validación de proyecto en `AiCopilotService.assistTasks()`.
- **Pruebas adicionales Java + PostgreSQL 15 (`P3AiStabilityPostgresTests`)**: `70/70 PASS` en suite Maven + JaCoCo (**55.88 %** líneas globales, **29.09 %** ramas, **38.33 %** líneas en `ai.controller`, **32.46 %** líneas en `ai.service`).
- **E2E Navegador real (`e2e-playwright/p3-ai-e2e.spec.ts`, Microsoft Edge + `dist/`)**: **2/2 PASS** (copiloto global, adjunto TXT, streaming SSE, concurrencia `[200, 429]`, enrutamiento `qwen2.5:3b`, `/assist/tasks` `200`, cancelación SSE).
- **Resiliencia con Ollama apagado**: `/api/v1/projects` sigue `200`, `/api/v1/ai/chat` retorna `503` (`AI_PROVIDER_ERROR`) y el drawer muestra mensaje controlado sin bloqueo.
