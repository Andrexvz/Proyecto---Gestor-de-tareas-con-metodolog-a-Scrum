# Informe Sprint 4 — Fase 3: Usabilidad y Accesibilidad (P2)

Fecha: 3 de diciembre de 2026 (America/Bogota).  
Rama activa: `feature/sprint-4-usability-accessibility` (basada en el checkpoint P1 `633c15e`; respaldo `backup/sprint-4-p1-before-p2`).

## 1. Alcance y estado general

Se completaron los bloques 1–4 de P2 en cuanto a calidad visual y contraste, accesibilidad de modales/teclado/lectores de pantalla, experiencia de usuario responsive y evaluación automatizada en navegador real (**Microsoft Edge** mediante `@playwright/test`, `@axe-core/playwright` y `lighthouse`) sobre Spring Boot + Gateway + PostgreSQL aislado (`scrum_block4_isolated_20261203`, `USE_LOCAL_STORE=false`).

**Pendiente obligatorio antes de cerrar definitivamente P2**: ejecución del protocolo de usabilidad con **5 participantes reales** ([PROTOCOLO_PRUEBAS_USABILIDAD.md](PROTOCOLO_PRUEBAS_USABILIDAD.md)). No se declaran conformidad WCAG total ni puntuaciones SUS simuladas.

## 2. Resumen de correcciones P2 (bloques 1–4)

- **Bloque 1 (Contraste y CSS)**: tokens WCAG AA (≥ 4.5:1) en `[data-theme="light"]`, `--color-amber-alert`, `.shadow-glow`, `.animate-gpu-pulse`, `.animate-fadeIn`, variantes claras para `.neon-card` / `.outer-neon-frame`, texto blanco garantizado en botones `.bg-iris-violet.text-paper` / `.bg-coral-red.text-paper` y soporte `@media (prefers-reduced-motion: reduce)`.
- **Bloque 2 (Accesibilidad)**: hook compartido `src/lib/useDialogA11y.ts` (pila de diálogos, *focus trap*, foco inicial, restauración del foco y `Escape`) integrado en `Modal.tsx`, `OnboardingModal.tsx`, `CommandPalette.tsx` y `AiCopilotDrawer.tsx`; controles de `MetricsView.tsx` convertidos a `<button type="button">` con `<table className="sr-only">` para el Donut; `aria-label` en botones de `AiCopilotDrawer.tsx` y `role="alert"`/`aria-live` en `ToastContext.tsx`.
- **Bloque 3 (UX y Responsive)**: confirmación modal accesible antes de eliminar tareas en `KanbanView.tsx` con guarda contra clics duplicados y cancelación segura; `overflow-x-auto` en `AuditLogModal.tsx` y márgenes/envoltorio responsive en `Modal.tsx`.
- **Bloque 4 (Ajustes tras auditoría `axe-core`)**:
  - `src/components/LoginView.tsx`: contenedor raíz migrado a `<main>` (eliminó `landmark-one-main` y `region`).
  - `src/components/DashboardView.tsx` y `src/components/MetricsView.tsx`: alineados `aria-label` con texto visible (eliminó `label-content-name-mismatch`) y `<svg aria-hidden="true">` en el Donut (eliminó `nested-interactive`).
  - `src/components/UIHelpers.tsx`: avatar `bg-iris-violet/20` actualizado a `text-lavender` para superar 4.5:1 en modo oscuro.
  - `src/index.css`: `.bg-iris-violet.text-paper` en modo oscuro ajustado a `#7c3aed` con `#ffffff` (5.70:1) y `--color-pulse-green` en modo claro ajustado a `#065f46`.

## 3. Pruebas reales en navegador (Microsoft Edge via Playwright)

Ejecutadas en `e2e-playwright/p2-usability-a11y.spec.ts` (`channel: 'msedge'`) contra Spring Boot (`:8080`), Gateway (`:3000`) y `scrum_block4_isolated_20261203`:

- **Responsive en 5 resoluciones (`360×800`, `390×844`, `768×1024`, `1366×768`, `1920×1080`)**: **PASS** en Login, Dashboard, Backlog, Sprints, Kanban, Métricas y Mi Trabajo (sin desbordamiento horizontal involuntario; apertura/cierre de menú móvil verificados).
- **Teclado, modales, confirmación y temas**: **PASS** (*focus trap* y restauración de foco en `CommandPalette`, cambio a modo claro y movimiento reducido, `AuditLogModal` a `360×800`, apertura/cierre con `Escape` en `AiCopilotDrawer`, y confirmación + cancelación con `Escape` al intentar eliminar una tarea en Kanban sin modificar datos).
- **Capturas reales generadas** (en `.p0-verification/p2-block4-screenshots/`): `01-login-360x800.png`, `02-mywork-360x800.png`, `02-mywork-1366x768.png`, `03-light-theme-modal-1366x768.png`, `04-audit-modal-light-360x800.png`, `05-ai-drawer-light-1366x768.png`, `06-kanban-delete-confirm.png`, `07-metrics-light-1366x768.png`.

## 4. Auditoría automatizada `axe-core` (tras correcciones residuales)

- **Correcciones residuales aplicadas**:
  - `src/index.css`: `.bg-coral-red/15.text-coral-red` en modo oscuro ajustado a `#fda4af` (conservando `var(--color-coral-red)` en modo claro).
  - `src/components/BacklogView.tsx`: selector rápido `Story Points` actualizado a `text-lavender`.
  - `src/components/KanbanView.tsx`: encabezados de columna actualizados de `<h3>` a `<h2>`.
- **Críticas**: **0** en todas las vistas analizadas.
- **0 violaciones totales**: `Login` (oscuro), `Backlog` (oscuro), `Kanban` (oscuro) y `Dashboard` (claro).
- **Hallazgos residuales clasificados** (sin afectar funcionalidad ni diseño):
  - *Serias*: etiquetas `pulse-green/15` y textos secundarios atenuados en tarjetas de `Sprints` y `MetricsView` en modo oscuro, y 2 avatares `bg-iris-violet/20` / `bg-lavender/20` en `Dashboard` oscuro.
  - *Moderadas*: `heading-order` en tarjeta secundaria de `MyWorkView` (`<h4>`).

## 5. Evaluación Lighthouse (sobre compilación de producción `dist/` en Microsoft Edge)

Medición reproducible sobre `http://localhost:3000/login` servido con `server.ts --prod` (`USE_LOCAL_STORE=false`, `NODE_ENV=production`):

| Perfil | Rendimiento | Accesibilidad | Buenas prácticas | SEO |
|---|---:|---:|---:|---:|
| Escritorio (`--preset=desktop`, `dist/` prod) | **100** | **100** | **100** | **100** |
| Móvil (predeterminado, `dist/` prod) | **98** | **100** | **100** | **100** |

*Causa de la medición previa de 54 en móvil*: la primera corrida se ejecutó contra el servidor de desarrollo Vite (`vite dev`, módulos ESM sin empaquetar ni minificar). Al servir la compilación optimizada `dist/`, la puntuación móvil alcanzó **98/100** sin sacrificar diseño, animaciones ni seguridad.

## 6. Revisión de dependencias (`--legacy-peer-deps`)

- `npm.cmd ls --depth=0`: `@playwright/test@1.65.2`, `@axe-core/playwright@4.14.1`, `lighthouse@13.7.0`.
- `npm.cmd audit`: **0 vulnerabilidades** (`info: 0, low: 0, moderate: 0, high: 0, critical: 0`).
- Incompatibilidad de pares observada: `esbuild@^0.25.0` en `devDependencies` frente a `peerOptional esbuild@^0.27.0 || ^0.28.0` de `vite@8.3.8` (cubierta internamente por `tsx` con `esbuild@0.28.2`, sin impacto en `vite build`).

## 7. Verificación final y entorno

- `npm.cmd run lint` (`tsc --noEmit`): **PASS** (0 errores).
- `npm.cmd run build` (`vite build`): **PASS** (534 ms).
- Pruebas automatizadas P2/UI (`p2-block3`, `p2-block2`, `p2-block1`, `ui-components`, `stage3-views`, `stage5-login-onboarding`, `metrics-audit`, `navigation`): **45/45 PASS**.
- Playwright + `axe-core` en `msedge`: **3/3 PASS**.
- `git -c core.safecrlf=false diff --check`: **PASS**.
- Procesos temporales (`:8080`, `:3000`) y contenedor `scrum_block4_isolated_20261203` **detenidos**; `scrum_task_db` detenido e intacto.
- **Evaluación humana**: [PROTOCOLO_PRUEBAS_USABILIDAD.md](PROTOCOLO_PRUEBAS_USABILIDAD.md) preparado para 5 participantes reales (**pendiente de ejecución; P2 no se declara cerrada definitivamente hasta completarla**).
- **Pendientes conservados**: **P0**, validación formal del **SRS 2.0**, rotación de secretos, **SMTP real**, **IA real en producción** y perfil `prod`.
