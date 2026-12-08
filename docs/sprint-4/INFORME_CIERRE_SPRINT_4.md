# Informe Final de Auditoría y Cierre del Sprint 4 — Agile Velocity

Fecha: 8 de diciembre de 2026 (America/Bogota)  
Proyecto: **Agile Velocity** — Gestor de Tareas con Metodología Scrum  
Repositorio GitHub: `https://github.com/Andrexvz/Proyecto---Gestor-de-tareas-con-metodolog-a-Scrum.git`  
Frontend público (Render Static Site): `https://agile-velocity-frontend.onrender.com`  
Backend público (Render Web Service Docker): servicio `agile-velocity-backend` conectado al Static Site mediante `VITE_API_BASE_URL`

---

## 1. Estado final del repositorio y sincronización Git

- **Árbol de trabajo (`git status -s`):** limpio (sin cambios sin guardar ni archivos sin rastrear antes de generar este informe).
- **Ramas principales sincronizadas con `origin`:**
  - `main` (`origin/main`): `292bb97` — *merge: promote qa to main (dashboard perspectives)*
  - `qa` (`origin/qa`): `ea8a3cd` — *merge: promote dev to qa (dashboard perspectives)*
  - `dev` (`origin/dev`): `a5e0c6d` — *merge: integrate feature/fix-dashboard-role-perspectives into dev*
- **Ramas `feature/*` integradas y eliminadas de forma segura (`git branch -d` + `git push origin --delete`):**
  - Eliminadas localmente (`16`): `feature/agile-velocity-ai`, `feature/fix-agile-velocity-pro`, `feature/fix-auth-validation`, `feature/fix-dashboard-role-perspectives`, `feature/fix-production-admin-access`, `feature/fix-sprint-creation`, `feature/gemini-verified-recovery`, `feature/performance-optimization`, `feature/sprint-3-integration`, `feature/sprint-4-functional-stabilization`, `feature/sprint-4-gemini-35-flash-lite`, `feature/sprint-4-integral-testing`, `feature/sprint-4-production-readiness`, `feature/sprint-4-security-hardening`, `feature/sprint-4-usability-accessibility`, `feature/ui-ux-modernization`.
  - Eliminadas en `origin` (`6`): `origin/feature/agile-velocity-ai`, `origin/feature/fix-auth-validation`, `origin/feature/fix-sprint-creation`, `origin/feature/performance-optimization`, `origin/feature/sprint-3-integration`, `origin/feature/ui-ux-modernization`.
- **Rama pendiente conservada para decisión (`feature/fix-java-warnings`, `e70a8d3`):**
  - Al comparar `e70a8d3` contra `main`: el tipado `TypeReference<Map<String, Object>>` y el retiro de `StoryPriority` en `AiCopilotService.java` **ya existen en `main`** (líneas 3 y 692), y `ScrumRole` en `AiContextService.java` **sí se utiliza actualmente en `main`** (línea 52). No contiene trabajo exclusivo pendiente de integrar; se conserva sin eliminar hasta autorización explícita.

### Inventario final de ramas tras la limpieza

| Categoría | Ramas | Estado |
|---|---|---|
| **Ramas protegidas (CONSERVADAS)** | `main`, `dev`, `qa` (y `origin/main`, `origin/dev`, `origin/qa`) | Activas y sincronizadas |
| **Respaldos históricos (CONSERVADOS)** | `backup/*` (`39` ramas) y `checkpoint/*` (`3` ramas) | Conservadas |
| **Rama pendiente (CONSERVADA)** | `feature/fix-java-warnings` (`e70a8d3`) | En espera de autorización para cierre |
| **`feature/*` integradas (`16` locales, `6` remotas)** | Listadas arriba | **Eliminadas de forma segura** |

---

## 2. Resultados consolidados reales (sin duplicación)

### 2.1 Base técnica del MVP (P0–P3 — `INFORME_SPRINT_4_FASE_4_PRUEBAS_INTEGRALES.md`)
- **Total consolidado P3 sin duplicados:** **221/221** pruebas automatizadas aprobadas (`0` fallidas, `0` omitidas):
  - Backend Java + PostgreSQL 15 aislado (`mvnw verify` + `MetricsPostgresTests`): **74/74 PASS**
  - Gateway P0 (`test/p0-security-gateway.test.ts`): **5/5 PASS**
  - Suite TypeScript Unit / UI / Store (`18` archivos `test/*.test.ts`): **113/113 PASS**
  - Integración Gateway + Spring Boot + Ollama (`e2e-full-integration` + `ai-copilot-integration`): **18/18 PASS**
  - Playwright E2E en navegador real (`Microsoft Edge` sobre `dist/`): **11/11 PASS**

### 2.2 Verificaciones de preparación y correcciones en producción (post-P3)
- **Nuevas pruebas unitarias Backend (`BootstrapAdminRunnerTests`, `HttpsPasswordResetDeliveryTests`):** **5/5 PASS** (ejecutadas dentro de suite focalizada de seguridad/contratos).
- **Nuevas pruebas Frontend `ExploreModal` (`test/explore-modal.test.ts` + `e2e-playwright/explore-modal.spec.ts`):** **3/3 TS PASS** + **3/3 Playwright PASS**.
- **Nuevas pruebas Frontend Perspectivas de Rol (`e2e-playwright/role-perspectives.spec.ts`):** **4/4 Playwright PASS** (Admin 4 perspectivas, usuario sin proyectos `Vista General`, multi-proyecto `PO + Dev`, roles individuales y rechazo de manipulación de `localStorage`).
- **Contenedor Docker `agile-velocity-backend:prod-verify` (límite `512 MB` RAM / `0.1 CPU`):**
  - Arranque completo con `SPRING_PROFILES_ACTIVE=prod` en `244.689 s`.
  - `GET /actuator/health`: **HTTP 200** `{"status":"UP"}`.
  - Liquibase: **22** changesets aplicados (`5` seed demo de `002-seed-data.sql` omitidos por `contextFilter: "!prod"`).
  - Consumo en reposo: **269 MiB / 512 MiB** (`52.54%`).

### 2.3 Usabilidad, Accesibilidad (`axe-core`) y Lighthouse
- **Lighthouse (`dist/` en Microsoft Edge, `INFORME_SPRINT_4_FASE_3_USABILIDAD.md`):**
  - **Escritorio:** Rendimiento **100**, Accesibilidad **100**, Buenas prácticas **100**, SEO **100**.
  - **Móvil:** Rendimiento **98**, Accesibilidad **100**, Buenas prácticas **100**, SEO **100**.
- **`axe-core`:** **0** violaciones críticas en todas las vistas analizadas; **0** violaciones totales en Login (oscuro), Backlog (oscuro), Kanban (oscuro) y Dashboard (claro). Hallazgos menores residuales documentados en P2/P3 sin afectar funcionalidad.

---

## 3. Errores detectados en despliegue, causas y soluciones

1. **Secretos históricos en `main` y cuentas demo en seed:**
   - *Causa:* `002-seed-data.sql` se ejecutaba incondicionalmente y `application.yml` tenía literales históricos en commits previos.
   - *Solución:* `contextFilter: "!prod"` en `db.changelog-master.yaml`, variables de entorno en `application.yml` / `application-prod.yml` y aprovisionamiento seguro vía `BootstrapAdminRunner` (`@Profile("prod")`).
2. **Error `services[1].plan` en `render.yaml`:**
   - *Causa:* Render Static Site (`runtime: static`) es gratuito por defecto y rechaza la propiedad `plan`.
   - *Solución:* eliminada `plan` de `agile-velocity-frontend` en `render.yaml` (`5176877`).
3. **HTTP 404 en Google Gemini (`Agile Velocity AI`):**
   - *Causa:* `gemini-2.5-pro` y `gemini-2.5-flash` devolvían HTTP 404 con la API Key gratuita; verificación real con `test-gemini.ps1` confirmó **`gemini-3.5-flash-lite`** (`generateContent` OK y `streamGenerateContent` HTTP 200).
   - *Solución:* configurado `gemini-3.5-flash-lite` para `AI_MODEL_FAST` y `AI_MODEL_DEEP`, y manejo explícito de `400/401/403/404/429/503` en `GeminiProviderAdapter.java` (`dab9fb4`), conservando Ollama y Groq.
4. **Botón «Explorar» (*Agile Velocity Pro*) sin acción:**
   - *Causa:* `AppShell.tsx` ejecutaba `onNavigate('dashboard')` cuando no había proyecto activo (no-op en Dashboard).
   - *Solución:* creado `ExploreModal.tsx` (lazy-loaded, `2.00 kB` gzip) con 8 acciones reales respetando roles (`5bf9152`).
5. **Administrador en producción mostraba `Enfoque: Developer`:**
   - *Causa:* `BootstrapAdminRunner` asignaba `role = ROLE_ADMINISTRADOR` sin `globalRole = "ADMIN"`, y `/auth/login`, `/auth/me` y `/users` devolvían `global_role` (`"USER"`).
   - *Solución:* añadido `User.resolveEffectiveGlobalRole()` en `User.java` y `admin.setGlobalRole("ADMIN")` en `BootstrapAdminRunner.java` (`e7771cd`).
6. **Selector de perspectivas mostraba todos los roles a usuarios estándar:**
   - *Causa:* `DashboardView.tsx` renderizaba las 4 perspectivas sin filtrar por membresía real y usaba heurísticas por email/título.
   - *Solución:* `allowedPerspectives` restringido a `isAdmin` o `project.myRole`, restablecimiento automático a `AUTO` y estado `Vista General` sin proyectos (`7675c4f`).

---

## 4. Seguridad, Infraestructura y Estado Funcional

- **Seguridad JWT y RBAC:** JWT firmado con secreto externo (`JWT_SECRET` autogenerado en Render), revocación persistente en PostgreSQL al cerrar sesión, registro público forzado a `ROLE_USER`, creación de usuarios restringida a `@PreAuthorize("hasRole('ADMINISTRADOR')")`, aislamiento de proyectos en `ProjectAuthorizationService` y `CORS_ALLOWED_ORIGINS` restringido al Static Site.
- **Despliegue en VS Code (local) y Render + Neon (producción):**
  - Local: `docker-compose.yml`, Spring Boot + Vite/TSX + Ollama opcional.
  - Producción (0 COP/mes): Render Web Service Docker (`agile-velocity-backend`, `ohio`, `512 MB` RAM, `-Xmx300m`, HikariCP máx. `5` conexiones), Render Static Site (`agile-velocity-frontend`, `public/_redirects` SPA) y PostgreSQL Neon Free (`ohio`, JDBC con `sslmode=require`).
- **Recuperación de contraseña:** implementada por HTTPS vía API de Brevo (`HttpsPasswordResetDelivery.java`, `PASSWORD_RESET_PROVIDER=brevo`) con `spring.mail.test-connection: false` y `management.health.mail.enabled: false` en `application-prod.yml`. Requiere configurar `BREVO_API_KEY`, `PASSWORD_RESET_FROM` y `PASSWORD_RESET_URL` en Render para quedar activa en vivo.
- **Roles Scrum:** Administrador, Product Owner, Scrum Master y Developer verificados en backend (`ProjectAuthorizationTests`) y frontend (`role-perspectives.spec.ts`, `explore-modal.spec.ts`).

---

## 5. Actividades pendientes para entrega final al SENA

1. **Pruebas humanas de usabilidad (5 participantes):** ejecutar [PROTOCOLO_PRUEBAS_USABILIDAD.md](PROTOCOLO_PRUEBAS_USABILIDAD.md) con usuarios reales y registrar los resultados reales (P2 permanece abierta en evaluación humana hasta completarla).
2. **Validación formal contra SRS 2.0:** el documento SRS 2.0 no estuvo disponible en el workspace durante el sprint; pendiente cotejo formal final.
3. **Verificación humana en URL pública (`https://agile-velocity-frontend.onrender.com`):**
   - Confirmar rotación de credenciales históricas en Neon/Render si alguna seguía activa.
   - Crear manualmente los 4 perfiles de evaluación y el proyecto de prueba desde el Panel Administrativo.
   - Activar/probar en vivo Brevo (`BREVO_API_KEY` + `PASSWORD_RESET_FROM`) si se demostrará recuperación de contraseña en la sustentación.
4. **Preparación de la sustentación comercial de 30 minutos:** guion, flujo de demostración por rol y respaldo de evidencias.
5. **Limpieza opcional de ramas Git:** autorizar si deseas eliminar las `16` ramas `feature/*` ya integradas en `main` (y decidir sobre `feature/fix-java-warnings`).
