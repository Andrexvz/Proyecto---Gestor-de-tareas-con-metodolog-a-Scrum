# Informe de Sprint 4 — Fase 4: Pruebas Integrales y Aceptación Técnica del MVP (P3)

Fecha: 2026-12-04  
Rama: `feature/sprint-4-integral-testing`  
Entornos aislados utilizados:
- `scrum_block4_isolated_20261203` (`PostgreSQL 15`, `:55434`, `USE_LOCAL_STORE=false`)
- `scrum_metrics_block3_20261203` (`PostgreSQL 15`, `:55433`, exclusivo para `MetricsPostgresTests`)
- `scrum_task_db`: detenido e intacto durante toda la fase.

---

## 1. Resultados consolidados por nivel de prueba (sin duplicación)

| Nivel / Entorno | Suite / Comando | Ejecutadas | Aprobadas | Fallidas | Omitidas |
| :--- | :--- | :---: | :---: | :---: | :---: |
| **Backend Java + PostgreSQL 15 aislado** | `mvnw verify` (`scrum_block4_isolated_20261203`) | `70` | `70` | `0` | `4` (`MetricsPostgresTests` por requerir `:55433`) |
| **Métricas PostgreSQL 15 aislado** | `MetricsPostgresTests` (`scrum_metrics_block3_20261203`) | `4` | `4` | `0` | `0` |
| **Gateway P0 (sin fallback JSON)** | `test/p0-security-gateway.test.ts` | `5` | `5` | `0` | `0` |
| **TypeScript Unit / UI / Store** | 18 suites `test/*.test.ts` (`--test-concurrency=1`) | `113` | `113` | `0` | `0` |
| **Integración Gateway + Spring + Ollama** | `e2e-full-integration.test.ts` (11) + `ai-copilot-integration.test.ts` (7) | `18` | `18` | `0` | `0` |
| **E2E Navegador real (Microsoft Edge + `dist/`)** | `p3-e2e-integral.spec.ts` (6) + `p3-ai-e2e.spec.ts` (2) + `p2-usability-a11y.spec.ts` (3) | `11` | `11` | `0` | `0` |
| **Compilación y tipos** | `tsc --noEmit`, `vite build` (`dist/`), `mvnw verify` (`jar`) | — | **PASS** | — | — |

**Total consolidado sin duplicados:** `221` pruebas automatizadas ejecutadas, **221 aprobadas**, `0` fallidas, `0` omitidas (tras ejecutar `MetricsPostgresTests` en su contenedor dedicado).

---

## 2. Funcionalidades y seguridad verificadas

- **Autenticación y JWT**: registro público forzando `ROLE_USER`, login válido/inválido (`401`), expiración/manipulación/revocación tras `logout` (`401`), recuperación de contraseña genérica sin fuga de token, CORS restrictivo.
- **Autorización y aislamiento (IDOR / RBAC)**: acceso cruzado entre proyectos bloqueado (`403`), creación de usuarios restringida a `ADMIN` (`403` para `ROLE_USER`), resolución de impedimentos exclusiva de `SM`, cierre de sprint exclusivo de `SM`, auditoría restringida a `ADMIN`/`SM` (`403` para `DEV`), y aislamiento de proyecto/conversación en IA (`403` en `/api/v1/ai/assist/tasks` y `/api/v1/ai/chat` para no miembros; `404` en conversaciones ajenas).
- **Ciclo Scrum completo en PostgreSQL real y navegador Edge**: proyectos, membresías, épicas, historias/backlog, sprints (único activo, cierre y velocity), Kanban (drag-and-drop, teclado, confirmación/cancelación de borrado, bloqueo de `DONE` por impedimento), comentarios, notificaciones, Mi Trabajo, auditoría y métricas reales (incluyendo estado vacío).
- **Agile Velocity AI (Ollama `qwen2.5:3b` y `qwen3:4b`)**: copiloto global, streaming SSE, adjuntos (`.txt`/`.csv` válidos, rechazo `.exe`/`.docx` corrupto), concurrencia `[200, 429]`, cancelación SSE, y resiliencia `503` con Ollama apagado sin afectar el resto de Agile Velocity ni activar fallback JSON.

---

## 3. Errores detectados y corregidos en P3

1. **`src/components/KanbanView.tsx` (Bloque 2)**: badge `Bloqueada` desbordaba en tarjetas con impedimento activo e interceptaba clics sobre `Gestionar impedimentos`. Corregido con `items-start` y `flex-wrap`.
2. **`backend/src/main/java/com/sena/scrum/ai/controller/AiController.java` (Bloque 3)**: `POST /api/v1/ai/assist/tasks` tenía `@PreAuthorize("hasAnyRole(...)")` bloqueando con `403` a miembros `ROLE_USER` válidos en `project_memberships`. Alineado a `@PreAuthorize("isAuthenticated()")` manteniendo la validación por proyecto en `AiCopilotService.assistTasks()`.
3. **`src/components/AppShell.tsx` (Bloque 4)**: añadido `aria-hidden="true"` al badge numérico de notificaciones; los hallazgos residuales de `axe-core` (`label-content-name-mismatch`, `color-contrast` en badges/métricas y `page-has-heading-one` en `/metrics`) quedan documentados como limitaciones menores sin declarar conformidad WCAG total.

---

## 4. Cobertura JaCoCo 0.8.12 y métricas Ollama

- **JaCoCo (`185` clases)**: `55.88 %` líneas (`2505/4483`), `29.09 %` ramas (`828/2846`), `48.55 %` instrucciones (`16347/33670`), `81.30 %` líneas en `com.sena.scrum.service`, `77.78 %` en `com.sena.scrum.security`, `38.33 %` en `com.sena.scrum.ai.controller`, `32.46 %` en `com.sena.scrum.ai.service`.
- **Ollama (`i5-13420H · 24 GB DDR5 · Intel UHD`)**: `qwen2.5:3b` (`19.02–19.78 tok/s`, `TTFT 2077 ms` frío / `60 ms` caliente); `qwen3:4b` (`13.96–14.26 tok/s`, `TTFT 4138 ms` frío / `81 ms` caliente); proceso servidor `ollama` `40.6 MB` WorkingSet / `59.9 MB` PrivateMB (tensores ejecutados vía Vulkan en memoria del runner/sistema).

---

## 5. Estado técnico del MVP local y bloqueos pendientes para producción

**Estado técnico del MVP local:** **APROBADO** para operación y demostración en entorno local controlado (PostgreSQL 15 + Spring Boot + Gateway `--prod` + Ollama opcional).  
**No está listo para despliegue a producción pública** mientras permanezcan abiertos los siguientes requisitos:

1. Validación formal contra el documento **SRS 2.0**.
2. Aceptación definitiva de **P0** y ejecución/aceptación del perfil **`prod`**.
3. **Rotación real de secretos**, contraseñas y usuarios demo.
4. Configuración y prueba de **SMTP real** para recuperación de contraseña.
5. Decisión y provisión de **IA en la nube** para producción (**P4**).
6. **Evaluación humana SUS** con 5 participantes reales (`PROTOCOLO_PRUEBAS_USABILIDAD.md`) y cierre de hallazgos residuales de accesibilidad de P2.

### Checklist de preparación para P4

- [x] Código fuente compilando (`mvn verify`, `tsc --noEmit`, `vite build`).
- [x] Regresión integral E2E + PostgreSQL + Gateway + Ollama (`221/221` pruebas).
- [x] Contenedores y procesos temporales detenidos (`docker ps` y `ollama*` vacíos; `scrum_task_db` intacto).
- [ ] Aprobar/resolver los 6 bloqueos de producción listados arriba antes de desplegar.
