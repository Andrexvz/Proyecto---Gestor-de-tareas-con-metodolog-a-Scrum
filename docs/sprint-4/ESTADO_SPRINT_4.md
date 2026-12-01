# Estado del Sprint 4 — Agile Velocity

Fecha: 1 de diciembre de 2026 (America/Bogota). Trabajo local en curso.

## Alcance y referencias

Solo P0 está autorizada para implementación, junto con las pruebas que la verifican. P1–P5 se planifican y quedan pendientes de autorización. No se permiten promociones, pushes ni despliegues públicos.

El usuario confirmó que el SRS 2.0 no está disponible. Se usan provisionalmente el PRD, la documentación técnica y los permisos implementados. Las ambigüedades de negocio se registran sin resolverlas mediante cambios de permisos. La validación formal contra el SRS permanece pendiente.

## Git y restauración

- Raíz real: `Proyecto---Gestor-de-tareas-con-metodolog-a-Scrum/`.
- Estado inicial: limpio, rama `main`, HEAD `adf1ca6`.
- `main`, `dev` y `qa` tenían el mismo árbol `3d3f8253782c679fb9bd9f8bfd13488f79936d68`.
- Base elegida: `dev` (`0474b85`), acorde con el flujo feature → dev → qa → main.
- Rama activa: `feature/sprint-4-security-hardening`.
- Restauración local: `backup/sprint-4-main-before-p0`, `backup/sprint-4-dev-before-p0`, `backup/sprint-4-qa-before-p0`.
- No se hicieron commits, merges, pushes ni cambios en las ramas protegidas.

## ECC y verificación

Se encontró ECC en `C:/Users/julia/.gemini/config/plugins/ecc` y estado local en `C:/Users/julia/.claude/ecc/state.db`. No apareció AGENTS.md dentro del workspace. Se leyeron las skills `verification-loop/SKILL.md` y `git-workflow/SKILL.md`; sus instrucciones de revisión son compatibles con Codex. No se presuponen hooks, comandos slash ni herramientas de Gemini disponibles aquí.

Safe Promotion Workflow aparece mencionado en los informes previos, sin una skill independiente localizada. Se aplica de forma explícita: respaldos, rama aislada, revisión del diff, comprobaciones y ninguna promoción sin autorización. Las seis etapas de Verification Loop se registrarán con resultados reales; no se inventará cobertura.

## Trabajo en curso

- Autenticación pública, recuperación sin filtraciones, JWT y cierre de sesión.
- Autorización por recurso/proyecto, relaciones cruzadas y aislamiento por membresía.
- Adjuntos IA, autorización contextual y eliminación de persistencia JSON implícita.
- Variables de entorno, perfiles dev/prod, CORS, Actuator y secretos históricos.
- Pruebas de seguridad y documentación de evidencia.

## Bloqueos y restricciones actuales

- SRS 2.0 ausente: confirmado por el usuario; validación formal pendiente.
- Docker no está en PATH ni en la ubicación estándar; WSL lista `docker-desktop` detenido. No se ha iniciado ni modificado la base principal.
- Conteos anteriores de tablas, proyectos, usuarios, sprints, historias y tareas no se consideran evidencia actual.
- No hay proveedor SMTP confirmado: recuperación deshabilitada por defecto.

## Siguiente paso exacto

Completar las correcciones P0, compilar el backend, ejecutar las pruebas aisladas de seguridad y la suite TypeScript, revisar el diff y registrar los resultados en `INFORME_SPRINT_4_FASE_1_SEGURIDAD.md`.

## Actualización de continuación — 1 de diciembre de 2026

Ubicación real actual: OneDrive/Imágenes/Desktop/PROYECTO SCRUM/Proyecto---Gestor-de-tareas-con-metodolog-a-Scrum. Se preservaron los cambios P0 sin commit, con main/dev/qa intactas.

Completado en esta continuación: dos stubs Mockito anidados separados; 15/15 pruebas focalizadas; Maven verify 46/46; corrección BodyInit del gateway; proxy async SMTP corregido tras fallo real de arranque; health mail condicionado a recuperación habilitada; mensaje público de validación Sprint conservado con excepción de negocio; fixtures TS parametrizados sin relajar aserciones; variables ejemplo alineadas; prueba HTTP real y evidencia guardada.

Resultado final: build frontend PASS; tipos PASS; TS 108 aprobadas/0 fallidas/1 omitida de 109; gateway P0 5/5; Java 46/46; diff --check PASS. Cobertura no medida. La suite TS se ejecutó secuencialmente en copia limpia porque las pruebas heredadas comparten JSON.

Docker sí fue localizado en AppData/Local/Programs/DockerDesktop. PostgreSQL 15 aislado scrum_p0_isolated_20261201, base scrum_p0_isolated, puerto 55432: 27 migraciones y validación Hibernate aprobadas; logout persistido verificado. Contenedor detenido y datos preservados. Principal scrum_task_db siguió detenido. Conteos de base principal siguen sin verificar.

Informe: INFORME_SPRINT_4_FASE_1_SEGURIDAD.md. Evidencias: EVIDENCIA_VERIFICACION_P0.txt, EVIDENCIA_POSTGRESQL_P0.txt; inventario ARCHIVOS_MODIFICADOS_P0.txt. Logs completos bajo .p0-verification (ignorado).

Pendiente: SRS 2.0 formal; rotación real de secretos históricos/usuarios demo; proveedor SMTP y prueba entrega; una prueba IA condicional; cobertura; pruebas ampliadas ZIP; perfil prod y actualización de copia representativa. No se declara aceptación completa de P0 ni producción lista. No se inició P1.

Siguiente paso exacto: revisar el informe y completar la aceptación pendiente de P0, empezando por perfil prod en la instancia aislada y evidencia ampliada de adjuntos/cobertura. No repetir auditoría general, no promover ni iniciar P1 sin autorización.
