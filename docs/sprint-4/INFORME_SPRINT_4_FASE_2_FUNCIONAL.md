# Informe Sprint 4 — Fase 2: Estabilización Funcional y Rendimiento (P1)

Fecha: 3 de diciembre de 2026 (America/Bogota).  
Rama activa: `feature/sprint-4-functional-stabilization` (checkpoint P0 `4c9a6ba`, respaldo `backup/sprint-4-p0-before-p1`).

## 1. Resumen ejecutivo y alcance

Se completó la verificación final de los cuatro bloques de la Fase 2 (P1) de estabilización funcional sobre Agile Velocity:

- **Bloque 1**: Contratos frontend/backend (login `globalRole`, provisión administrativa, notificaciones, miembros sin `passwordHash`, épicas y validación de historias).
- **Bloque 2**: Coherencia funcional (auditoría `TASK_COMMENT_CREATED`/`TASK_COMMENT_ADDED`, `USER_LOGIN`, `USER_CREATED`, `SPRINT_STARTED`, `myRole` real desde membresía y validación de código de proyecto/resolución de impedimentos).
- **Bloque 3**: Métricas reales desde PostgreSQL (eliminación de series/porcentajes ficticios, estados vacíos honestos, snapshots históricos verificables de sprints cerrados y `taskCounts` por estado).
- **Bloque 4**: Optimización de rendimiento backend/frontend (eliminación de `findAll()` y consultas N+1, reducción de recargas y peticiones duplicadas en `App.tsx`) y estabilización de Agile Velocity AI (`API_BASE` unificado, `401` coherente sin romper SSE, cancelación de streaming en Gemini, cuota RPM protegida ante rechazos `429` y preservación de Ollama `qwen2.5:3b` / `qwen3:4b`).
- **Limpieza técnica y regresión final**: eliminación segura de 6 importaciones Java sin uso y alineación de la etiqueta `Proyectos con Sprint activo` en `test/stage3-views.test.ts` tras el cambio del bloque 3.

No se realizaron commits, merges, push, despliegues públicos ni inicio de P2.

## 2. Limpieza técnica realizada

- Eliminación de importaciones sin uso detectadas en Java (compilación `javac -Xlint:unchecked,-deprecation` limpia con 0 advertencias):
  - `backend/src/main/java/com/sena/scrum/ai/controller/AiController.java`: `java.util.concurrent.Executors`.
  - `backend/src/main/java/com/sena/scrum/service/ImpedimentService.java`: `org.springframework.http.HttpStatus`, `org.springframework.web.server.ResponseStatusException`.
  - `backend/src/main/java/com/sena/scrum/service/TaskCommentService.java`: `org.springframework.http.HttpStatus`, `org.springframework.web.server.ResponseStatusException`.
  - `backend/src/test/java/com/sena/scrum/ProjectAuthorizationTests.java`: `java.time.LocalDate`.
- Se conservó `membershipRepository` en `SprintService.java` para no alterar la firma de constructor usada por las pruebas unitarias existentes de coherencia y autorización.

## 3. Resultados de regresión completa (ECC Verification Loop)

| Verificación | Alcance | Resultado |
|---|---|---|
| Compilación backend (`mvnw.cmd clean test-compile` con `-Xlint:unchecked,-deprecation`) | 130 clases principales + 10 clases de prueba | PASS (0 errores, 0 advertencias) |
| Suite Maven `verify` (`mvnw.cmd verify`) | 66 pruebas unitarias/seguridad/contratos/coherencia/rendimiento + 5 pruebas PostgreSQL opt-in omitidas en este paso + empaquetado `scrum-backend-1.0.0.jar` | 66/66 ejecutadas PASS (5 opt-in ejecutadas aparte) |
| Integración PostgreSQL 15 aislado (`MetricsPostgresTests,P1Block4PostgresTests`) | 4 pruebas de métricas reales (bloque 3) + 1 prueba de conteo SQL y aislamiento (bloque 4) | 5/5 PASS (total Java combinado: **71/71 PASS**) |
| Validación de tipos frontend (`npm.cmd run lint` -> `tsc --noEmit`) | Todo el proyecto TypeScript | PASS (0 errores) |
| Compilación frontend (`npm.cmd run build`) | `vite v8.3.8`, 2103 módulos | PASS (996 ms) |
| Pruebas Gateway P0 (`node --import tsx --test test/p0-security-gateway.test.ts`) | 5 pruebas de seguridad del gateway | 5/5 PASS |
| Suite TypeScript en copia aislada (`--test-concurrency=1`, 16 archivos) | Todos los módulos TS que no requieren servidor HTTP vivo en `:8080` (`stage3`–`stage8`, `p0`, `p1-coherence`, `p1-block4`, `real-metrics`, `metrics-audit`, `my-work`, `epics`, `tasks`, `navigation`, `ui-components`) | **108/108 PASS** (0 fallidas, 0 omitidas) |
| Pruebas E2E con servidor HTTP vivo (`e2e-full-integration.test.ts`) | Spring Boot (`:8080`) + Gateway (`:3000`) sobre `scrum_block4_isolated_20261203` | **11/11 PASS** |
| Integración IA con servidor HTTP vivo (`ai-copilot-integration.test.ts`) | Spring Boot (`:8080`, `AGILE_AI_OLLAMA_ENABLED=false`) + Gateway (`:3000`) | **6/7 PASS, 1 SKIPPED** (Ollama local `127.0.0.1:11434` con `ECONNREFUSED` y sin API key externa) |
| Revisión de seguridad y formato (`Select-String` + `git diff --check`) | Claves/logs en archivos frontend modificados y espacios/conflictos en diff | PASS (0 hallazgos) |

Nota: la advertencia JVM sobre *class sharing* procede de la instrumentación de Mockito en tiempo de ejecución de pruebas.

## 4. Evidencias de rendimiento (Bloque 4)

### 4.1 Backend — Consultas SQL medidas en PostgreSQL 15 aislado (Hibernate `Statistics`)

Escenario medido en `P1Block4PostgresTests` (2 proyectos propios + 1 ajeno, 1 sprint cerrado con evento `SPRINT_CLOSED`, 5 tareas con comentarios e impedimento):

- `ProjectService.getAllProjects`: **13** sentencias preparadas totales (sin `findAll()` para no administradores; carga por lotes `findByProjectIdIn`).
- `ProjectService.getProjectWorkspace`: **13** sentencias preparadas totales (sin `taskRepository.findAll()`, sin duplicar `mapToResponse`, sin N+1 de comentarios, impedimentos ni auditoría de sprints cerrados).
- `TaskService.getMyTasks(..., "all")`: **8** sentencias preparadas totales para 5 tareas (sin `findAll()` ni `2*N` consultas por tarea).
- Aislamiento verificado: el proyecto ajeno no aparece en `getAllProjects` y `getProjectWorkspace` rechaza su lectura con `AccessDeniedException`.

### 4.2 Frontend — Solicitudes HTTP (`src/App.tsx`)

- Cambio de pestaña en el mismo proyecto (`backlog` ↔ `sprints` ↔ `kanban` ↔ `metrics`): de **2 solicitudes por cambio** (`/workspace` + `/notifications`) a **0 solicitudes** mientras el proyecto siga cargado.
- `refreshAll` tras mutación dentro de un proyecto: de **5 solicitudes** (`/projects`, `/users`, `/notifications`, `/workspace`, `/notifications`) a **1 solicitud** (`/api/v1/projects/{id}/workspace`).

## 5. Inventario de Docker y recomendaciones

No se eliminó ningún contenedor, imagen ni volumen. Todos los contenedores quedaron **detenidos**.

| Contenedor | Imagen | Volumen / Montaje | Clasificación | Estado y recomendación |
|---|---|---|---|---|
| `scrum_task_db` | `postgres:15-alpine` | `proyecto---gestor-de-tareas-con-metodolog-a-Scrum_postgres_data` | Base principal de Agile Velocity | **Detenido e intacto.** Conservar siempre; no eliminar ni limpiar. |
| `scrum_block4_isolated_20261203` | `postgres:15-alpine` | Volumen anónimo `bb12f474...` | Pruebas aisladas P1 bloque 4 (reutilizado en regresión final) | **Detenido.** Reutilizable para futuras pruebas aisladas de Sprint 4; candidato a eliminación al cerrar Sprint 4. |
| `scrum_metrics_block3_20261203` | `postgres:15-alpine` | Volumen anónimo `f71b367a...` | Pruebas aisladas P1 bloque 3 (`MetricsPostgresTests`, reutilizado en regresión final) | **Detenido.** Candidato a eliminación si se consolida un único contenedor aislado. |
| `scrum_p0_isolated_20261201` | `postgres:15-alpine` | Volumen anónimo `ba867172...` | Pruebas temporales de seguridad P0 | **Detenido.** Candidato a eliminación tras aceptación definitiva de P0. |
| `postgres_api_java` | `postgres:16` | `postgres_api_java_data` | Otro proyecto (no Agile Velocity) | **Detenido.** No tocar. |
| `veterinaria-adso-mysql-1` | `mysql:8.4` | `veterinaria-adso_mysql_veterinaria_data` | Otro proyecto (no Agile Velocity) | **Detenido.** No tocar. |

Imágenes presentes en el host: `postgres:15-alpine`, `postgres:16`, `mysql:8.4`, `mysql:8.0`, `mongo:8`, `redis:7`, `adminer:latest`, `mcr.microsoft.com/mssql/server:2022-latest`. Si el usuario desea liberar espacio más adelante, puede autorizar la eliminación puntual de `scrum_p0_isolated_20261201`, `scrum_metrics_block3_20261203` y/o `scrum_block4_isolated_20261203` junto con sus volúmenes anónimos mediante `docker rm -v <nombre>`, sin usar `prune` global.

## 6. Pendientes conservados (P0, SRS y producción)

- **SRS 2.0**: documento no disponible; validación formal de reglas de negocio y permisos pendiente.
- **Secretos y credenciales**: rotación operativa pendiente de `JWT_SECRET`, contraseñas de PostgreSQL y contraseñas seed/demo.
- **SMTP real**: proveedor no configurado; recuperación de contraseña deshabilitada por defecto (`PASSWORD_RESET_ENABLED=false`).
- **IA en producción**: prueba condicional con proveedor real en nube/producción pendiente (local Ollama `qwen2.5:3b` y `qwen3:4b` conservado).
- **Aceptación de P0 y perfil `prod`**: verificación de perfil `prod`, cobertura global del 80%, pruebas ampliadas de adjuntos ZIP y migración sobre copia representativa de datos reales.
- **Pruebas HTTP en vivo**: ejecutadas y aprobadas contra `scrum_block4_isolated_20261203` (`e2e-full-integration.test.ts` 11/11 PASS; `ai-copilot-integration.test.ts` 6/7 PASS y 1 omitida por proveedor IA no disponible). Todos los procesos temporales y contenedores quedaron detenidos.
- **Limpieza diferida de Docker**: `scrum_metrics_block3_20261203` (`f71b367a...`) y `scrum_p0_isolated_20261201` (`ba867172...`) no comparten datos con `scrum_task_db` ni con las evidencias versionadas en `docs/sprint-4/`, por lo que pueden eliminarse posteriormente con `docker rm -v` cuando se autorice.
