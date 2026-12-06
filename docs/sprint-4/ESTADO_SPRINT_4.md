# Estado del Sprint 4 — Agile Velocity

Última actualización: 4 de diciembre de 2026 (America/Bogota). Recuperación SMTP implementada y verificada localmente en PostgreSQL aislado; recepción Gmail y apertura desde otro dispositivo pendientes de configuración local. Véase la última sección y [la guía SMTP](RECUPERACION_PASSWORD_SMTP.md). Las secciones anteriores conservan el historial del sprint.

## Alcance y referencias

Alcance vigente (3 de diciembre de 2026): exclusivamente bloque 3 de P1, métricas reales. Se conservan P0 y los bloques 1–2. El bloque 4 de P1 queda fuera de esta continuación; no iniciar P2. No se permiten promociones, pushes ni despliegues públicos. Las secciones anteriores se conservan como historial.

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

## Cierre del bloque 1 de P1 — 3 de diciembre de 2026

### Rama y restauración

Rama activa: `feature/sprint-4-functional-stabilization`, basada en el checkpoint local `4c9a6ba`. Respaldo `backup/sprint-4-p0-before-p1`. El checkpoint conserva los cambios P0 y sus archivos nuevos no ignorados; los datos, dependencias, secretos locales y artefactos ignorados permanecen en disco. Los cambios del bloque 1 siguen sin commit. No hubo merges ni pushes. La orden del bloque 2 de la sesión anterior no se ejecutó por un fallo de revisión automática; en ese momento no había cambios de ese bloque; la continuación posterior se registra abajo.

### Clasificación de pendientes P0

No hay un fallo crítico conocido en la evidencia P0 que bloquee continuar desarrollo local aislado. Esto no certifica ausencia absoluta de vulnerabilidades ni cierra P0 definitivamente.

- Desarrollo local: mantener recuperación deshabilitada sin SMTP; usar PostgreSQL aislado y secretos propios para pruebas; prueba con IA real condicionada a proveedor disponible. No usar datos principales.
- Producción/aceptación: rotación de secretos históricos y contraseñas demo, perfil prod, SMTP real, IA real, cobertura medible y pruebas ampliadas de adjuntos/migración representativa pendientes.
- SRS 2.0: documento no disponible, validación formal pendiente. No se modificó ni se redefinieron reglas ambiguas.

### Contratos corregidos

1. Login: AuthResponse y AuthController incluyen globalRole persistido. El registro público continúa forzando USER; provisión administrativa conserva las verificaciones P0 y no entrega token de suplantación.
2. Panel administrativo: envía role con ROLE_ADMINISTRADOR/ROLE_USER según la selección, coincidiendo con RegisterRequest, en lugar del campo globalRole ignorado por el servidor.
3. Notificaciones: POST /notifications/read devuelve success y la lista actualizada esperada por React. Los errores se presentan por el toast existente en vez de ocultarlos. TaskService crea notificación al asignar/reasignar; no duplica por cambios de estado, descripción o el mismo responsable, ni notifica una desasignación.
4. Miembros: respuesta conserva campos planos y añade user anidado con id, nombre, email y globalRole; nunca serializa entidades con passwordHash. Ambos mapeadores de membresías quedan alineados.
5. Épicas: respuesta de historia incluye epic anidada para nombre/color en backlog. PATCH distingue epicId omitido de null explícito, permitiendo desvincular. Campos opcionales de PATCH no imponen defaults que sobrescriban prioridad/puntos/completitud al editar la relación. Se conservan validaciones de proyecto y permisos P0.
6. Validación asociada al contrato de historias: descripción requerida en formulario existente; actualización rechaza título/descripción vacíos y puntos negativos. No se rediseñó la interfaz.

### Verificación específica (ECC Verification Loop, alcance solicitado)

- Maven: `-Dtest=P1ContractTests,AuthSecurityTests,ProjectAuthorizationTests test` — 35 aprobadas, 0 fallidas, 0 errores, 0 omitidas: 8 contratos nuevos + 12 autenticación + 15 autorización existentes. Incluye compilación Java.
- Pruebas nuevas verifican globalRole, rol administrativo deserializado, respuesta de lectura de notificaciones, miembros seguros anidados, épica y diferencia null/omitido, asignación sin duplicados, y desvinculación conservando campos omitidos.
- TypeScript: `node --import tsx --test --test-concurrency=1 test/stage5-login-onboarding.test.ts test/epics-and-impediments.test.ts` — 14 aprobadas, 0 fallidas, 0 omitidas.
- TS ejecutado en copia nueva `.p0-verification/block1-20261203`, sin copiar datos. Parte de la suite heredada usa JSON de fixtures; no equivale a integración Spring/PostgreSQL.
- `npm.cmd run lint` (tsc --noEmit): PASS.
- `git -c core.safecrlf=false diff --check`: PASS.
- Revisión de seguridad acotada: sin cambios en JWT, SecurityConfig ni restricciones P0; pruebas de autorización existentes preservadas y aprobadas. Revisión del diff limitada al bloque 1, sin auditoría general repetida.
- No se repitieron las suites completas, build de producción, Gateway ni integración PostgreSQL por la instrucción de ejecutar únicamente comprobaciones relacionadas. Los 46 Java, 108 TS y 5 Gateway aprobados de P0 siguen como evidencia histórica; no se presentan como ejecución completa actual. Cobertura no medida.

Logs locales: `.p0-verification/p1-block1-final.log` y `.p0-verification/p1-block1-ui.log`. Advertencia JVM de class sharing por Mockito conservada, sin error de compilación. No se arrancaron servicios ni se modificó PostgreSQL en esta continuación.

### Archivos del bloque

Backend: controller/AuthController.java, controller/NotificationController.java; model/dto/AuthResponse.java, ProjectMembershipResponse.java, UserStoryRequest.java, UserStoryResponse.java; service/AuthService.java, ProjectMembershipService.java, ProjectService.java, TaskService.java, UserStoryService.java. Todos bajo backend/src/main/java/com/sena/scrum.

Pruebas: backend/src/test/java/com/sena/scrum/P1ContractTests.java (nuevo); ProjectAuthorizationTests.java (solo adaptación del constructor TaskService a la dependencia NotificationService, sin retirar aserciones).

Frontend: src/App.tsx, src/components/DashboardView.tsx, src/components/StoryModal.tsx. Documentación: este archivo.

### Punto exacto de continuación

Bloque 1 finalizado con verificación específica. Detener aquí según la instrucción vigente. Pendiente revisar los cambios; no ejecutar bloques 2–4, suites finales de P1, promociones o P2 en esta continuación. P0 conserva sus pendientes documentados; P1 completa aún no finalizada. No se genera un informe final de P1 como si los bloques restantes estuvieran terminados.

## Cierre del bloque 2 de P1 — 3 de diciembre de 2026

### Correcciones y límites

- Auditoría: React reconoce TASK_COMMENT_CREATED y el alias histórico TASK_COMMENT_ADDED con la misma presentación. El filtro de comentarios en Spring consulta ambos nombres; no reescribe registros históricos.
- USER_LOGIN se registra después de autenticar correctamente. Un intento fallido no genera un evento de éxito. USER_CREATED registra al propio usuario en registro público y al administrador como actor en el alta administrativa, manteniendo como entidad al usuario creado. Los detalles no incluyen contraseñas ni tokens.
- SPRINT_STARTED se registra al pasar realmente a ACTIVE, dentro de la transacción existente; repetir el estado no duplica el evento. Se conservan las restricciones de inicio y de un único sprint activo. TASK_COMMENT_CREATED ya se generaba en TaskCommentService y queda verificado con una prueba específica.
- Las respuestas de tareas y proyectos obtienen myRole de la membresía del usuario autenticado en el proyecto correspondiente mediante ProjectAuthorizationService.roleForProject. Se elimina el valor DEVELOPER fijado en estos mapeadores. Se conserva ADMIN para la excepción administrativa ya existente de P0; no se redefine su autorización.
- El formulario de proyecto exige el código existente en ProjectRequest: 2–20 caracteres, letras mayúsculas, números, guion o guion bajo; nombre de 3–150 caracteres. La resolución de impedimentos exige el comentario de 3–500 caracteres de ImpedimentResolveRequest. Se validan los valores recortados antes de enviarlos y se mantienen los controles de permisos.
- No se modifican JWT, SecurityConfig, reglas ambiguas del SRS, datos, arquitectura ni diseño. No se retiraron pruebas ni funcionalidades. No se inició el bloque 3.

### ECC Verification Loop acotado

1. Compilación Java: PASS, ejecutada por Maven con las pruebas específicas.
2. Tipos: npm.cmd run lint (tsc --noEmit), PASS. Registro: .p0-verification/block2-types-final.log.
3. Comprobación estática: git -c core.safecrlf=false diff --check, PASS. El script lint del proyecto comprueba tipos; no se presenta como una ejecución de ESLint.
4. Pruebas Java: -Dtest=P1CoherenceTests,P1ContractTests,AuthSecurityTests,ProjectAuthorizationTests test — 43 aprobadas, 0 fallidas, 0 errores, 0 omitidas (7 + 8 + 12 + 16). BUILD SUCCESS. Registro: .p0-verification/block2-java-final.log.
5. Pruebas TypeScript: node --import tsx --test --test-concurrency=1 test/p1-coherence.test.ts test/stage8-comments-closure-audit.test.ts test/my-work-and-role-dashboard.test.ts test/epics-and-impediments.test.ts — 32 aprobadas, 0 fallidas, 0 omitidas. Registro: .p0-verification/block2-ui-final.log.
6. Revisión de seguridad y diff limitada al bloque: permisos P0 conservados y pruebas de autenticación/autorización aprobadas; eventos sin secretos; regresión de los ocho contratos del bloque 1 aprobada.

Las pruebas TypeScript se ejecutaron en la copia nueva .p0-verification/block2-20261203, sin copiar datos principales y secuencialmente porque las pruebas heredadas utilizan fixtures JSON compartidos. No constituyen integración real con Spring/PostgreSQL. Las pruebas Java usan mocks y validación Jakarta; no acceden a la base principal. No se iniciaron servicios ni se modificaron bases o volúmenes. Se mantiene el aviso JVM de class sharing asociado a Mockito, sin errores de compilación.

Por el alcance solicitado no se repitieron suites completas, Gateway, build de producción ni integración PostgreSQL. Los conteos completos de P0 y su integración aislada siguen siendo evidencia histórica, no resultados nuevos de este bloque. Cobertura no medida.

### Archivos de este bloque

- Backend: service/AuthService.java, AuditLogService.java, ProjectAuthorizationService.java, ProjectService.java, TaskService.java y SprintService.java; repository/AuditLogRepository.java, bajo backend/src/main/java/com/sena/scrum.
- Frontend: src/components/AuditLogModal.tsx, DashboardView.tsx, ImpedimentModal.tsx; src/types/scrum.ts; src/lib/functionalValidation.ts (nuevo).
- Pruebas: backend/src/test/java/com/sena/scrum/P1CoherenceTests.java (nuevo), ProjectAuthorizationTests.java (caso de rol real/aislamiento), AuthSecurityTests.java y P1ContractTests.java (adaptación de dependencias, conservando aserciones); test/p1-coherence.test.ts (nuevo).
- Documentación: este archivo. Los demás cambios del bloque 1 se conservaron.

### Pendientes y punto de detención

Bloque 2 implementado y verificado con el alcance anterior. Rama feature/sprint-4-functional-stabilization, HEAD 4c9a6ba; cambios de P1 sin commit, sin merges ni push. Detener aquí para revisión; los bloques 3–4 y la verificación final completa de P1 permanecen pendientes.

P0 no se declara definitivamente cerrada. Continúan pendientes la validación formal del SRS 2.0 (no disponible), rotación real de secretos y usuarios demo, SMTP y entrega real, IA real, cobertura, perfil prod y pruebas ampliadas de adjuntos/migración representativa. Los nombres de pruebas heredadas que mencionan SRS no equivalen a validación formal del documento ausente. No se inventaron permisos para resolver esa dependencia.

## Cierre del bloque 3 de P1 — 3 de diciembre de 2026

### Fuente y correcciones

Se conservan la rama feature/sprint-4-functional-stabilization, HEAD 4c9a6ba y todos los cambios locales anteriores. No hubo commits, merges, push ni inicio del bloque 4.

La fuente sigue siendo Spring Boot/PostgreSQL mediante los endpoints existentes de proyectos y workspace. No se agregó persistencia JSON, dependencia ni migración de esquema. La UI conserva tarjetas, SVG, colores, sombras, estilos de temas, controles y animaciones. Las series falsas se sustituyen por estados sin datos en los mismos contenedores; no se realizó una comparación visual automatizada con capturas.

Inventario acotado de valores artificiales corregidos:
- Dashboard: cuatro arrays fijos de sparklines con fallback a 6/3/10/18, recorridos SVG Burndown/Burnup fijos y etiquetas inventadas Día 1–14.
- Distribución: reparto de puntos pendientes con constantes 45% en progreso y 25% en pruebas, sin consultar estados de tareas.
- Indicadores: todos los proyectos figuraban como activos y el avance de puntos se denominaba velocidad global.
- MetricsView: fallback de velocidad media que incluía sprints abiertos; filtro de sprint sin historias que devolvía todas las tareas; comparación entre sprints denominada Burndown diario.
- Backend: puntos de sprints cerrados recalculados a partir de historias actuales, perdiendo el alcance tras devolver historias incompletas al backlog.

### Fórmulas y semántica

| Métrica | Cálculo y alcance |
| --- | --- |
| Proyectos registrados | Cantidad de proyectos devueltos por la autorización existente. |
| Proyectos con sprint activo | Proyectos autorizados cuyo activeSprint tiene estado ACTIVE. La etiqueta precisa esta condición porque no existe estado activo/inactivo de proyecto; no se inventa uno. |
| Tareas por estado | COUNT lógico de tareas del proyecto en TODO, IN_PROGRESS, TESTING y DONE, consultadas mediante TaskRepository.findByProjectId. Se devuelve taskCounts en ProjectResponse. |
| Distribución | tareas del estado / total de tareas × 100; geometría sin redondear, porcentaje visible redondeado. Cero tareas produce segmentos vacíos. Se muestran también conteos. |
| Avance por tareas | DONE / total de tareas × 100; sin tareas, estado vacío. |
| Puntos completados actuales | Suma de storyPoints de historias con isCompleted=true, usando la regla existente. Ausencia de puntos suma cero; no se asignan puntos ficticios. |
| Avance por puntos | puntos completados / puntos de alcance × 100; sin puntos se informa la ausencia en el indicador principal. No se denomina velocidad. |
| Velocidad de sprint cerrado | deliveredPoints persistidos al cierre. plannedPoints conserva el alcance al cierre, no se presenta como compromiso inicial de planificación. |
| Velocidad media | Suma de puntos entregados de cierres verificables / cantidad de esos cierres. Incluye cierres con entrega cero; excluye sprints activos, planificados y cierres sin evidencia. Se muestra con hasta dos decimales. |
| Tendencia entre sprints | Cierres verificables ordenados por closedAt, con puntos persistidos. La tabla mantiene sprints sin histórico y los identifica expresamente. |
| Burndown, Burnup y sparklines diarios | Sin datos históricos suficientes: no hay serie diaria de alcance, estimaciones, cambios de estado y entrega para reconstruirlos. Se muestra estado vacío, sin interpolaciones ni datos retroactivos. |

La evidencia de snapshot cerrado requiere estado CLOSED/COMPLETED, closedAt y evento SPRINT_CLOSED del sprint. Los valores por defecto de migraciones antiguas no bastan para afirmar una entrega histórica. La vía alternativa de cierre por cambio de estado ahora persiste plannedPoints, deliveredPoints y velocity antes de trasladar historias, y registra el cierre dentro de la misma transacción. No cambia quién puede cerrar ni el destino existente de las historias.

Los conteos de historias/tareas representan su pertenencia actual; no se presentan como conteos históricos al cierre. No existe una instantánea verificable del compromiso inicial. Las leyendas se ajustaron a esa limitación. Los sprints sin histórico siguen visibles en selector y tabla; al seleccionarlos se advierte que no hay histórico de puntos y la distribución corresponde a las tareas actuales.

### Pruebas y ECC Verification Loop

- Maven específico: -Dtest=MetricsPostgresTests,P1ContractTests,P1CoherenceTests,ProjectAuthorizationTests test — 35 aprobadas, 0 errores, 0 fallidas, 0 omitidas (4 + 8 + 7 + 16). Compilación Java y BUILD SUCCESS.
- Las cuatro pruebas nuevas de PostgreSQL comprueban conteos exactos en los cuatro estados; 5/13 puntos y exclusión de datos de otro proyecto; rechazo de lectura de proyecto/workspace ajeno; proyecto vacío, sprint sin tareas y puntos cero; conservación de 13 puntos de alcance y 5 entregados tras mover historias y editar estimaciones; snapshot en cierre alternativo; exclusión de un cierre legado sin evidencia.
- Regresión TypeScript aislada: real-metrics, stage4-sprints-metrics, metrics-audit y my-work-and-role-dashboard — 28 aprobadas, 0 fallidas, 0 omitidas. Incluye cinco pruebas nuevas de cálculos y renderizado. Las aserciones antiguas de etiquetas se actualizaron a los conceptos corregidos, sin eliminar pruebas.
- Pruebas TS heredadas ejecutadas secuencialmente en .p0-verification/block3-20261203 sin copiar datos principales. Su JSON de fixtures no sustituye PostgreSQL ni se usa como fuente del producto.
- Cobertura medida con Node para src/lib/metrics.ts: 100% líneas, 84,85% ramas y 100% funciones. No es cobertura global de Java ni del producto.
- npm.cmd run lint (tsc --noEmit): PASS. No hay ESLint configurado en este script.
- npm.cmd run build: PASS.
- git -c core.safecrlf=false diff --check: PASS.
- Revisión de seguridad/diff limitada a métricas: se mantienen requireActor, requireRead y roleForProject, además de permisos de cierre P0; no se modifican JWT ni SecurityConfig. Sin credenciales nuevas en archivos versionados.
- Regresiones P1 bloques 1–2: sus clases de contratos/coherencia permanecen aprobadas. No se repitió auditoría general ni suites completas/Gateway ajenas al alcance.

La primera regresión de UI detectó la pérdida de filas de cierres sin evidencia; se corrigió conservando filas y selector con estados explícitos. Los resultados anteriores son posteriores a esa corrección.

### PostgreSQL aislado y evidencia

Instancia nueva: scrum_metrics_block3_20261203, imagen postgres:15-alpine, PostgreSQL 15.20, base scrum_metrics_block3, usuario metrics_test, puerto publicado únicamente en 127.0.0.1:55433. Credenciales aleatorias de prueba transmitidas por entorno, no guardadas en fuentes. Arranque Spring real con 27 migraciones Liquibase y validación Hibernate.

Fixtures transaccionales revertidos: consulta posterior encontró 0 usuarios con dominio @metrics.test. El contenedor se detuvo al finalizar; se conservan contenedor y volumen. scrum_task_db y la instancia P0 permanecieron detenidos; no se conectó a bases originales.

MetricsPostgresTests es opt-in mediante METRICS_ISOLATED_TEST=block3, METRICS_TEST_PASSWORD y METRICS_TEST_JWT; su URL está fijada a la base aislada anterior. Fuera de ese entorno no intenta conectarse a la base por defecto. Las cuatro pruebas se ejecutaron realmente, no se omitieron en esta verificación.

Logs locales ignorados: .p0-verification/block3-java.log, block3-ui-regression.log, block3-ts.log, block3-types.log, block3-build.log, block3-coverage.log y block3-postgres.log.

### Archivos del bloque y pendientes

Backend: model/dto/ProjectResponse.java, SprintMetricResponse.java; repository/AuditLogRepository.java; service/ProjectService.java, SprintService.java, bajo backend/src/main/java/com/sena/scrum. Pruebas: MetricsPostgresTests.java nuevo y adaptación del constructor en ProjectAuthorizationTests.java.

Frontend: src/lib/metrics.ts nuevo; src/components/DashboardView.tsx, MetricsView.tsx; src/types/scrum.ts. Pruebas: test/real-metrics.test.ts nuevo; ajustes de etiquetas en metrics-audit.test.ts, stage4-sprints-metrics.test.ts y my-work-and-role-dashboard.test.ts. package.json incorpora la nueva prueba a la suite habitual. Documentación: este archivo.

Bloque 3 terminado con las limitaciones históricas indicadas. No se crean datos retroactivos ni se altera el SRS. Se mantienen los pendientes P0 (SRS 2.0 formal, secretos, SMTP, IA real, cobertura global, perfil prod y pruebas ampliadas). La optimización global N+1 y del workspace corresponde al bloque 4 y no se inició. Las comprobaciones completas finales de P1 siguen pendientes; no se declara P1 completa ni producción lista.

Punto exacto de continuación: revisión del bloque 3. Detener aquí; cualquier trabajo del bloque 4 requiere la siguiente instrucción del usuario.

## Cierre del bloque 4 de P1 — 3 de diciembre de 2026

### Correcciones realizadas

1. **Backend (optimización de consultas y N+1, conservando autorización P0 y métricas del bloque 3):**
   - `ProjectService.getAllProjects(User)`: para usuarios no administradores se reemplaza `projectRepository.findAll()` por `projectRepository.findAllById(userProjectIds)` (retorno inmediato si no tiene membresías) y se cargan por lotes `sprints`, `stories`, `tasks` y `memberships` mediante `findByProjectIdIn(...)`. Se conserva el aislamiento estricto por proyecto.
   - `ProjectService.getProjectWorkspace(Long, User)`: se elimina `taskRepository.findAll()` y las consultas duplicadas de `mapToResponse`; se reutilizan `sprints`, `stories`, `tasks`, `epics` y `memberships` ya consultados, se calcula `myRole` una sola vez por proyecto, se agrupan tareas por historia y conteos de historias por sprint en memoria para evitar cargas perezosas, y se cargan por lotes impedimentos abiertos (`ImpedimentRepository.countByTaskIdsAndStatus`), conteos de comentarios (`TaskCommentRepository.countByTaskIds`) y evidencia de sprints cerrados (`AuditLogRepository.findExistingEntityIds`).
   - `TaskService`: en `getMyTasks(User, "all")` para no administradores se reemplaza `taskRepository.findAll()` por `taskRepository.findByProjectIdIn(userProjectIds)` y se introduce `mapTasksToResponses(List<Task>)` con carga por lotes de impedimentos abiertos, comentarios y caché por proyecto de `roleForProject` en `getTasksBySprint`, `getTasksByStory` y `getMyTasks`.
   - `AiContextService`: se reemplaza la consulta N+1 por tarea de impedimentos abiertos (`findByTaskIdAndStatus`) por una sola consulta agrupada `impedimentRepository.countByTaskIdsAndStatus(...)`.

2. **Frontend (workspace y reducción de solicitudes HTTP duplicadas):**
   - `src/App.tsx`: se añaden referencias (`loadedWorkspaceProjectIdRef`, `activeWorkspaceRequestRef`, `loadedUserIdRef`) para evitar recargar el workspace al cambiar de pestaña dentro del mismo proyecto (`backlog`, `sprints`, `kanban`, `metrics`), omitir la petición redundante de `/api/v1/notifications` dentro de `loadProjectWorkspace`, actualizar únicamente el workspace en `refreshAll` cuando hay proyecto activo, descartar respuestas fuera de orden al cambiar de proyecto y limpiar el estado previo al cambiar de proyecto o cerrar/cambiar sesión de usuario. Se conservan diseño, animaciones y funcionalidades existentes.

3. **Estabilización de Agile Velocity AI:**
   - `src/lib/api.ts` y `src/lib/aiApi.ts`: se exportan `API_BASE`, `resolveApiUrl` y `handleUnauthorized` en `api.ts` y se unifican en `uploadAiDocument` y `streamAiChat`. Los errores HTTP `401` antes de iniciar el stream ejecutan `handleUnauthorized` (limpieza de token y notificación de sesión expirada) e invocan `callbacks.onError` con código `AI_UNAUTHORIZED` sin romper las respuestas SSE en streaming cuando la respuesta es `200 OK`.
   - `GeminiProviderAdapter.java`: se implementa la sobrecarga de 5 argumentos de `streamGenerate(..., isCancelled, onMetrics)` para respetar la cancelación del cliente en streaming SSE y aplicar `fastTimeoutSeconds`/`timeoutSeconds`; la API Key continúa enviándose únicamente en la cabecera `x-goog-api-key` (nunca en URLs ni logs).
   - `AiUsageService.java`: el registro en la ventana por minuto (`window.addLast(now)`) se mueve después de validar el presupuesto diario y el semáforo global, evitando consumir cuota RPM en peticiones rechazadas con `429`.
   - Se conservan Ollama local, `qwen2.5:3b` y `qwen3:4b`, PostgreSQL como fuente oficial (sin fallback silencioso a JSON) y la compatibilidad con proveedores en la nube (Gemini, Groq, OpenAI).

### Archivos modificados y nuevos del bloque 4

- Backend repositorios: `backend/src/main/java/com/sena/scrum/repository/SprintRepository.java`, `UserStoryRepository.java`, `TaskRepository.java`, `ProjectMembershipRepository.java`, `ImpedimentRepository.java`, `TaskCommentRepository.java`, `AuditLogRepository.java`.
- Backend servicios/IA: `backend/src/main/java/com/sena/scrum/service/ProjectService.java`, `TaskService.java`, `ai/service/AiContextService.java`, `ai/service/AiUsageService.java`, `ai/provider/GeminiProviderAdapter.java`.
- Frontend: `src/lib/api.ts`, `src/lib/aiApi.ts`, `src/App.tsx`.
- Pruebas: `backend/src/test/java/com/sena/scrum/P1Block4PerformanceTests.java` (nuevo), `backend/src/test/java/com/sena/scrum/P1Block4PostgresTests.java` (nuevo), `backend/src/test/java/com/sena/scrum/ProjectAuthorizationTests.java` (ajuste de stub `findAllById` en prueba de rol forjado), `test/p1-block4-performance-ai.test.ts` (nuevo).
- Documentación: `docs/sprint-4/ESTADO_SPRINT_4.md`.

### Resultados de pruebas y ECC Verification Loop (bloque 4)

- **Build frontend (`npm.cmd run build`)**: PASS (`vite v8.3.8`, 2103 módulos, 695 ms).
- **Tipos (`npm.cmd run lint` -> `tsc --noEmit`)**: PASS (0 errores).
- **Pruebas TypeScript bloque 4 (`node --import tsx --test test/p1-block4-performance-ai.test.ts`)**: 5/5 PASS (unificación de `API_BASE`, `401` en `streamAiChat` y `uploadAiDocument`, streaming SSE `200 OK`, verificación de `App.tsx`).
- **Pruebas Java bloque 4 y regresión P0/P1 (`./mvnw.cmd "-Dmaven.repo.local=C:/Users/julia/.m2/repository" "-Dtest=P1Block4PerformanceTests,AiModuleTests,P1ContractTests,P1CoherenceTests,AuthSecurityTests,ProjectAuthorizationTests" test`)**: 53/53 PASS, 0 fallos, 0 errores, 0 omitidas (`P1Block4PerformanceTests`: 4, `AiModuleTests`: 6, `P1ContractTests`: 8, `P1CoherenceTests`: 7, `AuthSecurityTests`: 12, `ProjectAuthorizationTests`: 16).
- **Integración PostgreSQL 15 aislado (`P1Block4PostgresTests`, contenedor `scrum_block4_isolated_20261203`, `postgres:15-alpine`, puerto `127.0.0.1:55434`, base `scrum_block4_isolated`, 27 migraciones Liquibase)**: 1/1 PASS (`listQueries=13`, `wsQueries=13`, `myTasksQueries=8`, aislamiento entre proyectos y snapshot histórico verificados). El contenedor de pruebas fue detenido al finalizar; `scrum_task_db`, `scrum_p0_isolated_20261201`, `scrum_metrics_block3_20261203` y sus volúmenes permanecen intactos y detenidos.
- **Revisión de seguridad (`Select-String` en `src/lib/api.ts`, `src/lib/aiApi.ts`, `src/App.tsx`)**: PASS (0 coincidencias de `sk-`, `api_key`, claves de proveedor o `console.log`).
- **Diff check (`git -c core.safecrlf=false diff --check`)**: PASS.

### Evidencias de rendimiento comparables

- **Consultas SQL medidas en PostgreSQL 15 aislado (Hibernate `Statistics`, 2 proyectos propios + 1 ajeno, 1 sprint cerrado, 5 tareas con comentarios e impedimento):**
  - `ProjectService.getAllProjects`: **13** sentencias preparadas totales (sin `findAll()` para no administradores; carga por lotes de colecciones).
  - `ProjectService.getProjectWorkspace`: **13** sentencias preparadas totales (frente al patrón anterior de `taskRepository.findAll()` + consultas duplicadas de `mapToResponse` + `2*N` consultas por tarea para impedimentos y comentarios + consulta por sprint cerrado).
  - `TaskService.getMyTasks(..., "all")`: **8** sentencias preparadas totales para 5 tareas (sin `findAll()` ni `2*N` consultas por tarea).
- **Solicitudes HTTP en frontend (`src/App.tsx`):**
  - Cambio de pestaña en el mismo proyecto (`backlog` ↔ `sprints` ↔ `kanban` ↔ `metrics`): reducido de **2 solicitudes por cambio** (`/workspace` + `/notifications`) a **0 solicitudes** mientras el proyecto siga cargado.
  - `refreshAll` tras mutación dentro de un proyecto: reducido de **5 solicitudes** (`/projects`, `/users`, `/notifications`, `/workspace`, `/notifications`) a **1 solicitud** (`/api/v1/projects/{id}/workspace`).

### Estado exacto del repositorio y pendientes

- Rama activa: `feature/sprint-4-functional-stabilization` (checkpoint P0 `4c9a6ba`, respaldo `backup/sprint-4-p0-before-p1`).
- Cambios de P1 (bloques 1, 2, 3 y 4) presentes en el árbol de trabajo sin commit, sin merges, sin push y sin inicio de P2.
- **Pendientes conservados (P0 / operativos / P1):**
  - Validación formal contra el **SRS 2.0** (documento no disponible).
  - Rotación operativa de secretos históricos y contraseñas demo/seed.
  - Proveedor **SMTP real** y prueba de entrega en producción/staging.
  - Prueba condicional de **IA en producción** con proveedor real configurado y aceptación del perfil `prod`.
  - Aceptación definitiva de **P0** (cobertura global, pruebas ampliadas de ZIP/adjuntos, migración sobre copia representativa).
  - **Cierre definitivo de P1**: ejecutar la **suite completa de regresión** (Java `verify` completo + suite TypeScript completa + verificación de contrato/métricas en conjunto) antes de declarar P1 cerrada.

### Siguiente paso exacto para finalizar P1

Ejecutar la suite completa de regresión de backend y frontend (incluyendo las suites Java completas y la suite TypeScript completa en copia aislada, más `MetricsPostgresTests` si se reactiva su contenedor aislado) y validar los resultados antes de consolidar o cerrar P1.

## Verificación final y cierre de P1 — 3 de diciembre de 2026

- **Informe completo**: [INFORME_SPRINT_4_FASE_2_FUNCIONAL.md](INFORME_SPRINT_4_FASE_2_FUNCIONAL.md).
- **Limpieza técnica**: eliminadas 6 importaciones Java sin uso en `AiController.java`, `ImpedimentService.java`, `TaskCommentService.java` y `ProjectAuthorizationTests.java`; compilación `javac -Xlint:unchecked,-deprecation` con 0 errores y 0 advertencias.
- **Regresión Java completa**:
  - `mvnw.cmd verify`: **66/66 PASS** + empaquetado `scrum-backend-1.0.0.jar`.
  - `MetricsPostgresTests,P1Block4PostgresTests` (reutilizando `scrum_metrics_block3_20261203` y `scrum_block4_isolated_20261203` detenidos al finalizar): **5/5 PASS** (total Java: **71/71 PASS**).
- **Regresión Frontend / Gateway / TS**:
  - `npm.cmd run lint` (`tsc --noEmit`): **PASS**.
  - `npm.cmd run build` (`vite v8.3.8`): **PASS**.
  - `node --import tsx --test test/p0-security-gateway.test.ts`: **5/5 PASS**.
  - Suite TypeScript completa en copia aislada (16 archivos sin servidor vivo en `:8080`, alineando la etiqueta `Proyectos con Sprint activo` en `test/stage3-views.test.ts`): **108/108 PASS**.
  - Las pruebas `e2e-full-integration.test.ts` y `ai-copilot-integration.test.ts` requieren backend HTTP vivo en `127.0.0.1:8080` (no levantado en esta corrida).
- **Docker**: inventario registrado en `INFORME_SPRINT_4_FASE_2_FUNCIONAL.md`; `scrum_task_db` y todos los contenedores permanecen **detenidos e intactos**. No se ejecutaron `prune` ni `down -v`.
- **Estado Git**: rama `feature/sprint-4-functional-stabilization`, checkpoint local P1 confirmado y respaldo `backup/sprint-4-p1-before-p2` creado; sin merges, sin push y sin inicio de P2.
- **Pruebas HTTP en vivo (cierre definitivo P1)**:
  - Entorno reutilizado: `scrum_block4_isolated_20261203` (`127.0.0.1:55434`), Spring Boot (`:8080`) y Gateway (`:3000`) iniciados temporalmente con `USE_LOCAL_STORE=false`, credenciales efímeras y membresías PO/SM/DEV sembradas en `CBA` vía API administrativa; procesos y contenedor detenidos al finalizar.
  - `test/e2e-full-integration.test.ts`: **11/11 PASS** (autenticación, RBAC multi-rol, proyectos/workspace desde PostgreSQL, CRUD de historias, bloqueo DONE por impedimentos, comentarios y auditoría, Mi Trabajo, puente `:3000`, regresión 401, sprints dinámicos, cierre de sprint y transiciones Kanban).
  - `test/ai-copilot-integration.test.ts`: **6/7 PASS, 1 SKIPPED** (`Proveedor AI no configurado en este entorno; omitiendo prueba en vivo.` — Ollama local en `127.0.0.1:11434` inaccesible con `ECONNREFUSED` y sin API key externa configurada).
  - `test/stage3-views.test.ts`: verificada la alineación de la etiqueta `Proyectos con Sprint activo` conservando todas las aserciones de las 4 tarjetas KPI del `DashboardView`.
  - Docker: `scrum_metrics_block3_20261203` y `scrum_p0_isolated_20261201` usan volúmenes anónimos independientes (`f71b367a...`, `ba867172...`) sin datos compartidos con `scrum_task_db`; pueden eliminarse posteriormente sin perder evidencias ni datos principales (conservados sin eliminar en esta ejecución).
- **Pendientes conservados (P0 y producción no resueltos)**: validación formal del **SRS 2.0**, rotación de secretos históricos/demo, proveedor **SMTP real**, prueba de **IA real en producción** y aceptación definitiva de **P0** (perfil `prod`, cobertura global, adjuntos ZIP y migración sobre copia representativa).
- **Siguiente paso exacto**: revisar el checkpoint e `INFORME_SPRINT_4_FASE_2_FUNCIONAL.md` antes de autorizar cualquier promoción o inicio de P2.

## P2 Bloque 1: Calidad visual y contraste — 3 de diciembre de 2026

- **Rama y base**: `feature/sprint-4-usability-accessibility` creada desde el checkpoint P1 `633c15e`; respaldo `backup/sprint-4-p1-before-p2` conservado. Sin commits, merges, push ni inicio del bloque 2.
- **Correcciones en `src/index.css`**:
  - **Contraste en modo claro (`[data-theme="light"]`)**: ajustados los tokens de acento y texto secundario para superar WCAG AA (>= 4.5:1) sobre `--color-carbon` (`#ffffff`) y `--color-obsidian` (`#f1f5f9`), conservando `--color-paper: #020617` sobre fondos claros y asegurando texto `#ffffff` en botones/pestañas `.bg-iris-violet.text-paper` y `.bg-coral-red.text-paper`.
  - **Clases y tokens faltantes/inconsistentes**: añadidos `--color-amber-alert` (`#FBBF24` oscuro / `#b45309` claro, usado en `OnboardingModal.tsx`), `.shadow-glow` (oscuro y claro, usado en `EpicManagerModal.tsx` y `MetricsView.tsx`), `.animate-gpu-pulse` (usado en `SkeletonLoader.tsx` y `DashboardView.tsx`), `@keyframes fadeIn` / `.animate-fadeIn` (usado en `MetricsView.tsx`), y variantes `[data-theme="light"]` para `.neon-card`, `.outer-neon-frame` y `::selection`.
  - **Movimiento reducido**: añadido soporte `@media (prefers-reduced-motion: reduce)` en CSS además de `[data-reduced-motion="true"]`.
- **Mediciones reales de contraste (antes → después en modo claro sobre `#f1f5f9` / `#ffffff`)**:
  - `--color-signal-teal`: `#19D9E8` (**1.73:1** sobre `#ffffff`) → `#0e7490` (**4.89:1** sobre `#f1f5f9`; `text-void` sobre `signal-teal`: **1.65:1** → **5.12:1**).
  - `--color-pulse-green`: `#30D99B` (**1.82:1** sobre `#ffffff`) → `#047857` (**5.01:1** sobre `#f1f5f9`).
  - `--color-acid-lime` / `--color-amber-alert`: `#FBBF24` (**1.67:1** sobre `#ffffff`) → `#b45309` (**4.58:1** sobre `#f1f5f9`).
  - `--color-coral-red`: `#F43F5E` (**3.67:1** sobre `#ffffff`) → `#be123c` (**5.74:1** sobre `#f1f5f9`; `#ffffff` sobre `coral-red`: **6.29:1**).
  - `--color-iris-violet`: `#A855F7` (**3.96:1** sobre `#ffffff`) → `#6d28d9` (**6.49:1** sobre `#f1f5f9`; `#ffffff` sobre `iris-violet`: **7.10:1**).
  - `--color-lavender`: `#C084FC` (**2.64:1** sobre `#ffffff`) → `#7e22ce` (**6.37:1** sobre `#f1f5f9`).
  - `--color-fog`: `#64748b` (**4.34:1** sobre `#f1f5f9`) → `#475569` (**6.92:1** sobre `#f1f5f9`).
  - `--color-ash`: `#94a3b8` (**2.56:1** sobre `#ffffff`) → `#526075` (**6.39:1** sobre `#ffffff`, **5.83:1** sobre `#f1f5f9`).
  - Modo oscuro (`:root` sobre `#0E1624`): todos los tokens conservan contraste >= 4.5:1 (`coral-red` 4.94:1, `iris-violet` 4.58:1, `fog` 7.07:1, `bone` 16.86:1).
- **Verificación (ECC Verification Loop)**:
  - `npm.cmd run lint` (`tsc --noEmit`): **PASS**.
  - `npm.cmd run build` (`vite v8.3.8`, 2103 módulos, 485 ms): **PASS**.
  - `node --import tsx --test test/p2-block1-contrast-css.test.ts test/ui-components.test.ts test/stage3-views.test.ts test/stage5-login-onboarding.test.ts test/metrics-audit.test.ts`: **33/33 PASS** (0 fallos, 0 omitidas).
  - `git -c core.safecrlf=false diff --check`: **PASS**.
  - Nota: estas pruebas verifican los tokens CSS, relaciones de contraste calculadas y renderizado de componentes; no sustituyen una auditoría visual completa en navegador ni declaran conformidad WCAG total.
- **Archivos modificados/nuevos**: `src/index.css`, `test/p2-block1-contrast-css.test.ts`, `docs/sprint-4/ESTADO_SPRINT_4.md`.
- **Pendientes conservados**: P0 (aceptación perfil `prod`, cobertura global, adjuntos ZIP, migración representativa), validación formal **SRS 2.0**, rotación de secretos históricos/demo, **SMTP real**, **IA real en producción**, y P2 bloques restantes.
- **Siguiente paso exacto**: revisar los cambios del bloque 1 de P2 antes de autorizar el bloque 2.

## P2 Bloque 2: Accesibilidad — 3 de diciembre de 2026

- **Rama y alcance**: `feature/sprint-4-usability-accessibility` (conserva P0, P1 y P2 bloque 1). Sin commits, merges, push ni inicio del bloque 3.
- **Correcciones implementadas**:
  - **Hook compartido `src/lib/useDialogA11y.ts`**: implementa pila de diálogos anidados (solo el diálogo superior procesa `Escape`), *focus trap* (`Tab` / `Shift+Tab` + guardia `focusin` para impedir escape al fondo), foco inicial (`initialFocusRef` o primer elemento enfocable), restauración del foco al elemento previo al cerrar y bloqueo de scroll del `body` sin duplicar lógica.
  - **Modales y drawer**: `src/components/ui/Modal.tsx`, `src/components/OnboardingModal.tsx`, `src/components/CommandPalette.tsx` y `src/components/ai/AiCopilotDrawer.tsx` integrados con `useDialogA11y`, `role="dialog"`, `aria-modal="true"` y `tabIndex={-1}`.
  - **Navegación por teclado y SVG accesible en `src/components/MetricsView.tsx`**: filas de comparación de sprints y leyenda del gráfico Donut convertidas de `<div onClick>` a `<button type="button">` con `aria-pressed` y anillo `focus-visible:ring-2`; segmentos `<circle>` del SVG habilitados con `tabIndex={0}`, `role="button"`, `aria-label`, `aria-pressed` y `Enter`/`Space`; añadida `<table className="sr-only">` con el resumen de distribución de tareas. Verificado `0` valores positivos de `tabIndex` en `src/`.
  - **Lectores de pantalla y regiones vivas**: añadidos `aria-label` a los 5 botones de acción de mensajes, `<input type="file">` y `<textarea>` en `AiCopilotDrawer.tsx`; actualizado `src/context/ToastContext.tsx` para usar `role="alert"` / `aria-live="assertive"` en errores y `role="status"` / `aria-live="polite"` en el resto de notificaciones.
- **Verificación (ECC Verification Loop)**:
  - `npm.cmd run lint` (`tsc --noEmit`): **PASS** (0 errores).
  - `npm.cmd run build` (`vite v8.3.8`, 2104 módulos, 579 ms): **PASS**.
  - `node --import tsx --test test/p2-block2-a11y.test.ts test/p2-block1-contrast-css.test.ts test/ui-components.test.ts test/metrics-audit.test.ts test/navigation.test.ts test/stage5-login-onboarding.test.ts`: **35/35 PASS** (0 fallos, 0 omitidas).
  - `git -c core.safecrlf=false diff --check`: **PASS**.
  - **Limitación de navegador real**: se intentó verificar `http://localhost:4173/login` mediante el subagente de navegador, pero Chrome no tenía habilitado el puerto de depuración remota (`DevToolsActivePort` ausente / `ENOENT`), por lo que la comprobación interactiva en navegador real queda pendiente y no se declaran pruebas en navegador ejecutadas ni conformidad WCAG total.
- **Archivos modificados/nuevos del bloque 2**: `src/lib/useDialogA11y.ts` (nuevo), `src/components/ui/Modal.tsx`, `src/components/OnboardingModal.tsx`, `src/components/CommandPalette.tsx`, `src/components/ai/AiCopilotDrawer.tsx`, `src/components/MetricsView.tsx`, `src/context/ToastContext.tsx`, `test/p2-block2-a11y.test.ts` (nuevo), `docs/sprint-4/ESTADO_SPRINT_4.md`.
- **Pendientes conservados**: P0 (aceptación perfil `prod`, cobertura global, adjuntos ZIP, migración representativa), validación formal **SRS 2.0**, rotación de secretos históricos/demo, **SMTP real**, **IA real en producción**, comprobación interactiva en navegador real con DevTools/lector de pantalla y P2 bloques restantes.
- **Siguiente paso exacto**: revisar los cambios del bloque 2 de P2 antes de autorizar el bloque 3.

## P2 Bloque 3: Experiencia de usuario y responsive — 3 de diciembre de 2026

- **Rama y alcance**: `feature/sprint-4-usability-accessibility` (conserva P0, P1 y P2 bloques 1–2). Sin commits, merges, push ni inicio del bloque 4.
- **Correcciones implementadas**:
  - **Confirmación accesible antes de eliminar tareas en `src/components/KanbanView.tsx`**: reemplazada la eliminación directa al pulsar el icono de papelera por un diálogo `Modal` (`Confirmar eliminación de tarea`) reutilizando `Modal` y `Button`, con estado `deletingTask` y guarda `if (!deleteTarget || deletingTask) return` para evitar solicitudes `DELETE` duplicadas, permitiendo cancelar con `Escape` o `Cancelar` sin modificar datos, y conservando `PointerSensor` + `KeyboardSensor` para drag-and-drop táctil/teclado y el desplazamiento horizontal del tablero Kanban.
  - **Desplazamiento y ajuste en pantallas pequeñas en `src/components/AuditLogModal.tsx`**: cambiado `overflow-hidden` por `overflow-x-auto overflow-y-auto max-h-[55vh] sm:max-h-[460px]` para evitar recorte horizontal de la tabla en `360×800` / `390×844`, y añadido `aria-label="Filtrar por tipo de evento"` y `w-full sm:w-auto` al selector.
  - **Contención responsive en `src/components/ui/Modal.tsx`**: ajustado relleno `px-4 sm:px-6 py-4 sm:py-5`, `max-h-[72vh] overflow-y-auto` en el cuerpo y `flex-wrap` en el pie para evitar desbordamiento de botones en `360px`.
  - **Revisión de contenedores responsive**: verificados `overflow-x-auto` en tablas de `MyWorkView.tsx`, `MetricsView.tsx`, `SafeMarkdown.tsx` y menú móvil `md:hidden` en `AppShell.tsx`.
- **Verificación (ECC Verification Loop) y limitación de navegador real**:
  - `npm.cmd run lint` (`tsc --noEmit`): **PASS** (0 errores).
  - `npm.cmd run build` (`vite v8.3.8`, 2104 módulos, 604 ms): **PASS**.
  - `node --import tsx --test test/p2-block3-ux-responsive.test.ts test/p2-block2-a11y.test.ts test/p2-block1-contrast-css.test.ts test/ui-components.test.ts test/stage3-views.test.ts test/stage5-login-onboarding.test.ts test/metrics-audit.test.ts test/navigation.test.ts`: **45/45 PASS** (0 fallos, 0 omitidas).
  - `git -c core.safecrlf=false diff --check`: **PASS**.
  - **Navegador real (Edge / Brave / Playwright)**: Playwright no está instalado en el proyecto (`ERR_MODULE_NOT_FOUND`). Microsoft Edge y Brave están instalados, pero al iniciarlos en modo headless con `--remote-debugging-port=9222` sobre un perfil temporal, el puerto `127.0.0.1:9222` quedó inaccesible (`ECONNREFUSED`). Todos los procesos temporales (Spring Boot `:8080`, Gateway `:3000`) y `scrum_block4_isolated_20261203` fueron detenidos al finalizar. No se inventan capturas ni resultados de renderizado en navegador real ni se declara conformidad WCAG total.
- **Archivos modificados/nuevos del bloque 3**: `src/components/KanbanView.tsx`, `src/components/AuditLogModal.tsx`, `src/components/ui/Modal.tsx`, `test/p2-block3-ux-responsive.test.ts` (nuevo), `docs/sprint-4/ESTADO_SPRINT_4.md`.
- **Pendientes conservados**: P0 (aceptación perfil `prod`, cobertura global, adjuntos ZIP, migración representativa), validación formal **SRS 2.0**, rotación de secretos históricos/demo, **SMTP real**, **IA real en producción**, verificación visual interactiva en navegador real en los 5 viewports (`360×800`, `390×844`, `768×1024`, `1366×768`, `1920×1080`) y bloque 4 de P2.
- **Siguiente paso exacto**: revisar los cambios del bloque 3 de P2 antes de autorizar el bloque 4.

## P2 Bloque 4: Evaluación de usabilidad y accesibilidad — 3 de diciembre de 2026

- **Informes y protocolo**: [INFORME_SPRINT_4_FASE_3_USABILIDAD.md](INFORME_SPRINT_4_FASE_3_USABILIDAD.md) y [PROTOCOLO_PRUEBAS_USABILIDAD.md](PROTOCOLO_PRUEBAS_USABILIDAD.md).
- **Configuración de navegador**: instalados `@playwright/test`, `@axe-core/playwright` y `lighthouse` en `devDependencies` (`package.json` y `package-lock.json` sincronizados); configurado `playwright.config.ts` con `channel: 'msedge'` sin instalar Chrome ni alterar configuraciones globales.
- **Pruebas reales en Microsoft Edge (`e2e-playwright/p2-usability-a11y.spec.ts` sobre `scrum_block4_isolated_20261203` + Spring Boot `:8080` + Gateway `:3000`, `USE_LOCAL_STORE=false`)**: **3/3 PASS** (5 resoluciones `360×800`, `390×844`, `768×1024`, `1366×768`, `1920×1080` sin desbordamiento horizontal; menú móvil; *focus trap* y restauración de foco en `CommandPalette`; modo claro y movimiento reducido; `AuditLogModal` a `360×800`; `AiCopilotDrawer` + `Escape`; confirmación y cancelación de eliminación en Kanban).
- **Auditoría `axe-core` y correcciones aplicadas**:
  - Corregidos `<main>` en `LoginView.tsx`, `aria-label` en `DashboardView.tsx`/`MetricsView.tsx`, `<svg aria-hidden="true">` en Donut de `MetricsView.tsx`, `text-lavender` en `UIHelpers.tsx`, `.bg-iris-violet.text-paper` (`#7c3aed`) y `--color-pulse-green` claro (`#065f46`) en `src/index.css`.
  - Resultado final `axe-core`: **0 violaciones críticas**; **0 violaciones totales** en Login, Dashboard (oscuro y claro) y Mi Trabajo; residuales documentados en `INFORME_SPRINT_4_FASE_3_USABILIDAD.md`.
- **Lighthouse (`http://localhost:3000/login`, Microsoft Edge)**: Escritorio **90 / 100 / 100 / 100**; Móvil (sobre `vite dev`) **54 / 100 / 100 / 100** (Rendimiento / Accesibilidad / Buenas prácticas / SEO).
- **Verificación final**: `tsc --noEmit` **PASS**, `vite build` **PASS**, `45/45` pruebas automatizadas P2/UI **PASS**, `git diff --check` **PASS**; procesos temporales y `scrum_block4_isolated_20261203` detenidos.
- **Pendientes conservados**: ejecución humana del protocolo SUS con 5 participantes reales (para cerrar P2), **P0**, validación formal del **SRS 2.0**, rotación de secretos, **SMTP real**, **IA real en producción** y aceptación del perfil `prod`. No iniciar P3.

## Verificación final y respaldo de P2 — 3 de diciembre de 2026

- **Correcciones residuales**: `.bg-coral-red/15.text-coral-red` en modo oscuro (`#fda4af`), `text-lavender` en selector `Story Points` de `BacklogView.tsx`, y `<h2>` en columnas de `KanbanView.tsx`.
- **Re-auditoría `axe-core` (`msedge` sobre `dist/` prod)**: **0 violaciones totales** en `Login`, `Backlog`, `Kanban` y `Dashboard` (claro); **0 violaciones críticas** en todo el recorrido; **3/3** pruebas Playwright PASS.
- **Lighthouse sobre compilación de producción (`server.ts --prod`, `dist/`)**:
  - Escritorio: **100 / 100 / 100 / 100** (Rendimiento / Accesibilidad / Buenas prácticas / SEO).
  - Móvil: **98 / 100 / 100 / 100** (la puntuación previa de 54 correspondía a `vite dev` sin empaquetar).
- **Dependencias**: `npm audit` con **0 vulnerabilidades** (`@playwright/test@1.65.2`, `@axe-core/playwright@4.14.1`, `lighthouse@13.7.0`), conservando `package.json` y `package-lock.json` sincronizados.
- **Verificación técnica**: `tsc --noEmit` **PASS**, `vite build` **PASS**, **45/45** pruebas automatizadas P2/UI **PASS**, `git diff --check` **PASS**. Procesos temporales y `scrum_block4_isolated_20261203` detenidos.
- **Checkpoint y respaldo**: commit local de P2 en `feature/sprint-4-usability-accessibility` y rama de respaldo `backup/sprint-4-p2-before-p3` (sin merges ni push). P2 permanece abierta hasta ejecutar `PROTOCOLO_PRUEBAS_USABILIDAD.md` con 5 personas reales.

## P3 Bloque 1: Pruebas funcionales del backend y seguridad — 3 de diciembre de 2026

- **Rama y base**: `feature/sprint-4-integral-testing` creada desde el checkpoint P2 `43bfcb9` (conservando `backup/sprint-4-p2-before-p3` y todos los respaldos previos; sin merges, push ni inicio del bloque 2 de P3).
- **Entorno aislado**: pruebas ejecutadas con `scrum_block4_isolated_20261203` (PostgreSQL 15 en `127.0.0.1:55434`, `USE_LOCAL_STORE=false`, `scrum_task_db` detenido e intacto), con credenciales efímeras y cuentas de prueba exclusivas. Contenedor detenido al cierre (`docker ps` vacío).
- **Cobertura añadida (`backend/src/test/java/com/sena/scrum/P3FunctionalSecurityPostgresTests.java`)**:
  - `fullHttpSecurityAndIsolationSuite`: HTTP real (`MockMvc` + Spring Security + JWT + PostgreSQL 15) para `401` sin token, prevención de escalamiento de privilegios en `/auth/register`, `401` en login inválido, `/auth/forgot-password` genérico sin fuga de token, preflight CORS (`http://localhost:5173` vs origen no confiable), protección de `/api/v1/users` (`403` para `ROLE_USER`, `201` para `ADMIN`, sin `passwordHash`), rechazo de JWT manipulado/expirado/revocado tras `logout`, y aislamiento entre proyectos / IDOR (`403` en workspace ajeno y `DELETE` prohibido para `DEV`).
  - `fullScrumLifecycleHttpOnPostgres`: ciclo E2E completo vía HTTP sobre PostgreSQL para proyectos, membresías (`PO`, `SM`, `DEV`), épicas (CRUD + desvinculación preservando historias), historias y backlog (incluyendo validación `400`), sprints (crear, asignar, iniciar, regla de único sprint activo, cerrar con `plannedPoints=8`/`deliveredPoints=5`), tareas y transiciones Kanban (`TODO -> IN_PROGRESS -> TESTING -> DONE`), eliminación (`200 {"ok":true}`), comentarios, impedimentos (`403` al resolver como `DEV`, `200 RESOLVED` como `SM`), notificaciones y `me/tasks`, métricas reales del workspace y bitácora de auditoría (`403` `DEV`, `200` `SM`).
- **Verificación (ECC Verification Loop) y JaCoCo 0.8.12**:
  - Suite Maven + PostgreSQL aislado (`P3FunctionalSecurityPostgresTests`, `P1Block4PostgresTests`, `AuthSecurityTests`, `JwtSecurityTests`, `ProjectAuthorizationTests`, `P1ContractTests`, `P1CoherenceTests`, `AiModuleTests`, `P1Block4PerformanceTests`, `ScrumBackendApplicationTests`): **69/69 PASS** (`0` fallos, `0` errores, `0` omitidas en la corrida).
  - Diferenciación explícita documentada en [MATRIZ_PRUEBAS_FUNCIONALES.md](MATRIZ_PRUEBAS_FUNCIONALES.md): `66` unitarias/Mockito + `3` integración PostgreSQL 15 real (`MetricsPostgresTests` quedó fuera del filtro por usar `scrum_metrics_block3` en `:55433`; Gateway/TS/Playwright corresponden a P3 Bloque 2).
  - Cobertura JaCoCo 0.8.12 (`185` clases): **47.62 %** líneas (`2135/4483`), **42.75 %** instrucciones (`14393/33670`), **24.74 %** ramas (`704/2846`), **52.62 %** métodos (`1226/2330`); núcleo funcional en `com.sena.scrum.service` **81.30 %** líneas (`1039/1278`) y `com.sena.scrum.config` **97.22 %** (`70/72`).
- **Pendientes conservados**: validación formal del **SRS 2.0**, aceptación definitiva de **P0**, rotación real de secretos/demo, **SMTP real**, **IA real en producción**, aceptación del perfil `prod`, evaluación humana SUS con 5 participantes reales (P2), hallazgos residuales de a11y de P2 y **P3 Bloque 2** (Gateway, almacenamiento simulado, E2E navegador y regresión integral).
- **Siguiente paso exacto**: revisar `docs/sprint-4/MATRIZ_PRUEBAS_FUNCIONALES.md` y los cambios de P3 Bloque 1 antes de iniciar **P3 Bloque 2**.

## P3 Bloque 2: Pruebas E2E integrales — 3 de diciembre de 2026

- **Entorno real aislado**: `scrum_block4_isolated_20261203` (`PostgreSQL 15`, `:55434`) + Spring Boot (`:8080`) + Gateway `--prod` sirviendo `dist/` (`:3000`, `USE_LOCAL_STORE=false`), con `scrum_task_db` detenido e intacto.
- **Error real detectado y corregido**: en `src/components/KanbanView.tsx` (líneas 130–131), el badge `Bloqueada` desbordaba en tarjetas con impedimento activo e interceptaba clics sobre `Gestionar impedimentos`; corregido con `items-start` y `flex-wrap` + recompilación de `dist/`.
- **Pruebas E2E en Microsoft Edge (`channel: 'msedge'`)**:
  - `e2e-playwright/p3-e2e-integral.spec.ts` (nuevo): **6/6 PASS** (`37.3s`) cubriendo autenticación/sesión expirada/logout, registro de usuario/proyecto/miembros/métricas vacías, Backlog/épicas/Story Points/validación, Sprints/Kanban (drag-and-drop, teclado, impedimentos, confirmación/cancelación de borrado), Mi Trabajo/Auditoría/cierre de Sprint/métricas reales y RBAC en UI + backend (`403`).
  - `e2e-playwright/p2-usability-a11y.spec.ts` (regresión P2): **3/3 PASS** (`5` viewports, focus trap/teclado y `axe-core` sin violaciones críticas).
  - Evidencias en `.p0-verification/p3-block2-screenshots/` (`01-auth-invalid.png` a `09-audit-log.png`, sin credenciales ni tokens).
- **Gateway y TypeScript**:
  - `test/p0-security-gateway.test.ts`: **5/5 PASS** (sin fallback JSON en producción ni ante caída de upstream).
  - `test/e2e-full-integration.test.ts`: **11/11 PASS** sobre PostgreSQL real.
  - `test/ai-copilot-integration.test.ts`: **6/7 PASS** (`1` fallo condicional en prueba `7` por `503` al no haber API key externa de IA configurada en el entorno aislado; aserción conservada).
  - `npm.cmd run lint` (`tsc --noEmit`) **PASS** y `npm.cmd run build` (`vite build`) **PASS** (`437 ms`).
- **Cierre de entorno**: Spring Boot, Gateway y `scrum_block4_isolated_20261203` detenidos (`docker ps` vacío).
- **Pendientes conservados**: cobertura JaCoCo global/IA, validación formal **SRS 2.0**, aceptación definitiva de **P0**, rotación real de secretos/demo, **SMTP real**, **IA real en producción**, aceptación del perfil `prod`, evaluación humana SUS con 5 participantes reales (P2) y hallazgos residuales de a11y de P2.
- **Siguiente paso exacto**: revisar los resultados de P3 Bloque 2 y [MATRIZ_PRUEBAS_FUNCIONALES.md](MATRIZ_PRUEBAS_FUNCIONALES.md) antes de autorizar **P3 Bloque 3** / cierre de Sprint 4.

## P3 Bloque 3: Inteligencia Artificial, Rendimiento y Estabilidad — 3 de diciembre de 2026

- **Informe detallado**: [INFORME_PRUEBAS_IA_RENDIMIENTO.md](INFORME_PRUEBAS_IA_RENDIMIENTO.md).
- **Proveedor IA (Ollama conservado)**: `qwen2.5:3b` (`1.8 GB`, rápido) y `qwen3:4b` (`2.33 GB`, razonamiento profundo). Decisión de IA en la nube diferida a P4.
- **Resolución de prueba fallida y corrección detectada**:
  - Causa raíz de `503 !== 200` en `test/ai-copilot-integration.test.ts` (prueba 7): `ollama serve` estaba apagado en `127.0.0.1:11434`. Al iniciarlo temporalmente con `AI_PROVIDER=ollama` y `OLLAMA_ENABLED=true`, la suite pasó **7/7 PASS** (`39.56 s`) sin modificar aserciones.
  - Corregido en `backend/src/main/java/com/sena/scrum/ai/controller/AiController.java`: `POST /api/v1/ai/assist/tasks` cambiado de `@PreAuthorize("hasAnyRole(...)")` a `@PreAuthorize("isAuthenticated()")` para no bloquear con `403` a miembros `ROLE_USER` autorizados por `ProjectAuthorizationService`.
- **Rendimiento controlado de Ollama (`i5-13420H · 24 GB DDR5 · Intel UHD`)**:
  - `qwen2.5:3b`: **COLD** `TTFT=2077 ms`, `Total=3582 ms`, `19.02 tok/s`; **WARM** `TTFT=60 ms`, `Total=2134 ms`, `19.78 tok/s`.
  - `qwen3:4b`: **COLD** `TTFT=4138 ms`, `Total=9868 ms`, `13.96 tok/s`; **WARM** `TTFT=81 ms`, `Total=5694 ms`, `14.26 tok/s`.
- **Pruebas funcionales, estabilidad y cobertura JaCoCo**:
  - `e2e-playwright/p3-ai-e2e.spec.ts` (`msedge`, `dist/`): **2/2 PASS** (copiloto global, adjunto TXT, SSE, concurrencia `[200, 429]`, enrutamiento `qwen2.5:3b`, `/assist/tasks` `200`, cancelación SSE).
  - Resiliencia con Ollama apagado: `/api/v1/projects` responde `200`, `/api/v1/ai/chat` responde `503` y la UI muestra error amigable sin bloqueo.
  - Suite Maven + PostgreSQL aislado (`P3AiStabilityPostgresTests` + 10 suites previas): **70/70 PASS**; cobertura JaCoCo subida de **47.62 % -> 55.88 %** líneas y **24.74 % -> 29.09 %** ramas (`ai.controller` **38.33 %**, `ai.service` **32.46 %**).
- **Cierre de entorno**: `Spring Boot`, `Gateway`, `ollama serve` y `scrum_block4_isolated_20261203` detenidos (`docker ps` y `Get-Process ollama*` vacíos).
- **Pendientes conservados**: validación formal **SRS 2.0**, aceptación definitiva de **P0**, rotación real de secretos/demo, **SMTP real**, **IA en la nube (P4)**, aceptación del perfil `prod`, evaluación humana SUS con 5 participantes reales (P2) y hallazgos residuales de accesibilidad de P2.
- **Siguiente paso exacto**: revisar [INFORME_PRUEBAS_IA_RENDIMIENTO.md](INFORME_PRUEBAS_IA_RENDIMIENTO.md) antes de autorizar **P3 Bloque 4** / cierre final de P3.

## P3 Bloque 4: Regresión general y aceptación técnica del MVP — 4 de diciembre de 2026

- **Informe consolidado**: [INFORME_SPRINT_4_FASE_4_PRUEBAS_INTEGRALES.md](INFORME_SPRINT_4_FASE_4_PRUEBAS_INTEGRALES.md).
- **Regresión completa ejecutada (`221/221 PASS`, sin duplicados)**:
  - `mvnw verify` + JaCoCo (`scrum_block4_isolated_20261203`): **70/70 PASS** (`MetricsPostgresTests` `4` omitidas aquí y ejecutadas **4/4 PASS** en `scrum_metrics_block3_20261203`).
  - Prueba negativa añadida en `P3AiStabilityPostgresTests.java`: usuario ajeno recibe `403` en `/api/v1/ai/assist/tasks` y `/api/v1/ai/chat` con `projectId` de otro proyecto.
  - `test/p0-security-gateway.test.ts`: **5/5 PASS**; 18 suites TS unit/UI: **113/113 PASS**; `e2e-full-integration.test.ts` + `ai-copilot-integration.test.ts` (Ollama real): **18/18 PASS**; Playwright Edge (`p3-e2e-integral`, `p3-ai-e2e`, `p2-usability-a11y`): **11/11 PASS**.
  - `tsc --noEmit`: **PASS**; `vite build`: **PASS**.
- **Cierre de entorno**: `Spring Boot`, `Gateway`, `ollama serve`, `scrum_block4_isolated_20261203`, `scrum_metrics_block3_20261203` y `scrum_task_db` detenidos (`docker ps` y `ollama*` vacíos).
- **Estado técnico**: MVP local **aprobado técnicamente**; **no apto para producción pública** hasta cerrar los pendientes de **SRS 2.0**, aceptación definitiva **P0**, perfil `prod`, rotación de secretos, **SMTP real**, **IA en la nube (P4)**, evaluación humana **SUS** (5 participantes) y hallazgos residuales de accesibilidad de P2.

## P4 Bloque 1: Seguridad y preparación para producción — 4 de diciembre de 2026

- **Rama y base**: `feature/sprint-4-production-readiness` creada desde `05b6b98` (conservando `backup/sprint-4-p3-before-p4`).
- **Informe**: [INFORME_PREPARACION_PRODUCCION.md](INFORME_PREPARACION_PRODUCCION.md).
- **Limpieza y control de versiones**: `130` archivos Java principales + `12` de prueba compilados con `0` advertencias; añadido `test-results/` a `.gitignore` sin eliminar evidencias ni datos.
- **Aceptación del perfil `prod` (`scrum_block4_isolated_20261203`, `USE_LOCAL_STORE=false`, `OLLAMA_ENABLED=false`)**:
  - Rechazo de arranque inseguro (`EXIT_CODE=1`), `/actuator/health` `200 UP`, `/v3/api-docs` y `/actuator/env` bloqueados, CORS estricto, login + `/projects` `200` sin Ollama, `/ai/chat` `503` sin fallback JSON.
- **Cierre de entorno**: `Spring Boot`, `Gateway` y `scrum_block4_isolated_20261203` detenidos (`docker ps` vacío, `scrum_task_db` intacto).
- **Pendientes conservados**: validación formal **SRS 2.0**, aceptación definitiva de **P0**, rotación real de secretos/demo, **SMTP real**, decisión de **IA remota**, evaluación humana **SUS** con 5 participantes reales y hallazgos residuales de accesibilidad de P2. No iniciar Bloque 2 sin autorización.
- **Limpieza de 8 advertencias Java (4 de diciembre de 2026)**: eliminados `membershipRepository` sin uso en `ImpedimentService`, `SprintService` y `TaskCommentService` (conservando constructores compatibles con las pruebas), `foreignProject` en `P1Block4PerformanceTests`, y las 4 importaciones sin uso (`JsonNode`, `ByteArrayOutputStream`, `ZipEntry`, `ZipOutputStream`) en `P3AiStabilityPostgresTests`. Verificado con `mvnw clean test -Dtest=P1Block4PerformanceTests,P1CoherenceTests,ProjectAuthorizationTests,P3AiStabilityPostgresTests` (**28/28 PASS** sobre PostgreSQL aislado) y `git diff --check` (**PASS**).
- **Corrección de autenticación rápida y registro público (4 de diciembre de 2026)**:
  - **Causa raíz**: en `scrum_block4_isolated_20261203`, los 4 usuarios demo tenían contraseña de pruebas `Block4Test!2026` mientras `LoginView.tsx` (`handleQuickLogin`) enviaba `Password123!`; además `LoginView.tsx` no exponía botón/modal para `POST /api/v1/auth/register`.
  - **Corrección**: sincronizado el hash BCrypt de los 4 usuarios demo en `scrum_block4_isolated_20261203` con `Password123!` (sin tocar `scrum_task_db`) y añadido modal accesible `"Crear cuenta"` en `LoginView.tsx` (nombre, correo, contraseña y confirmación, forzando `ROLE_USER` en servidor).
  - **Verificación en Microsoft Edge (`http://localhost:3000/login`, `dist/`)**: `QUICK_LOGIN_ALL_4: PASS` (Admin, PO, SM, Dev) y `PUBLIC_REGISTER_AND_RBAC: PASS` (`ROLE_USER`, `USER`, `403` en `/api/v1/audit-logs`); `tsc --noEmit` y `vite build` **PASS**. Servicios (`scrum_block4_isolated_20261203`, `ollama serve`, Spring Boot `127.0.0.1:8080`, Gateway `:3000`) activos para las pruebas humanas.
- **Medición Lighthouse sobre `/dashboard` autenticado (`dist/`, `server.ts --prod`, 4 de diciembre de 2026)**:
  - **Móvil (antes — mediana de 3 corridas: `95`, `96`, `95`)**: Performance **95/100**, Accessibility **100/100**, Best Practices **100/100**, SEO **100/100**, FCP **2.32 s** (`2317 ms`), LCP **2.32 s** (`2317 ms`), TBT **9 ms**, CLS **0**.
  - **Optimización aplicada (`index.html` + `src/main.tsx`)**: carga asíncrona no bloqueante de Google Fonts sin manejadores inline (`media="print"` en `index.html` y cambio a `'all'` desde `src/main.tsx` cumpliendo CSP `script-src 'self'`), recompilando `dist/`.
  - **Móvil (después — mediana de 3 corridas: `98`, `98`, `98`)**: Performance **98/100**, Accessibility **100/100**, Best Practices **100/100**, SEO **100/100**, FCP **2.01 s** (`2006 ms`), LCP **2.01 s** (`2006 ms`), TBT **0 ms**, CLS **0**.
  - **Diagnóstico de red y waterfall (`PID 12236` en `:3000`, `dist/`)**: `index.js` (`120 KB`), `vendor-react.js` (`221 KB`), `vendor-motion.js` (`123 KB`), `vendor-dnd.js` (`52 KB`), `index.css` (`97 KB`) servidos sin compresión HTTP en `server.ts` (`~613 KB` transferidos en frío, lo que explica la diferencia entre Lighthouse headless `98/100` y Chrome DevTools con estrangulamiento Slow 4G).
  - **Optimización estructural (`vite.config.ts` + `server.ts`)**: exclusión de `vendor-dnd` de `modulePreload` en `vite.config.ts` y compresión HTTP `gzip` con caché en memoria (`zlib.gzipSync`) + `immutable` en `server.ts` para `dist/assets/*`, reduciendo la transferencia total en `/dashboard` de **613 KB** a **175.0 KB** (`-71.5 %`).
  - **Móvil final (mediana de 3 corridas: `100`, `100`, `100`)**: Performance **100/100**, Accessibility **100/100**, Best Practices **100/100**, SEO **100/100**, FCP **1.25 s** (`1245 ms`), LCP **1.25 s** (`1245 ms`), TBT **0 ms**, CLS **0**.
  - **Escritorio**: Performance **85/100**, Accessibility **100/100**, Best Practices **100/100**, SEO **100/100**, FCP **1.66 s** (`1656 ms`), LCP **1.66 s** (`1656 ms`), TBT **37 ms**, CLS **0**.

## Recuperación real de contraseñas — 4 de diciembre de 2026

- **Alcance vigente de esta continuación**: recuperación Gmail SMTP solicitada expresamente; rama `feature/sprint-4-production-readiness`. Cambios anteriores de Lighthouse, registro y limpieza preservados. SRS 2.0 y base principal sin modificaciones; sin commits, merges ni pushes.
- **Causa raíz**: recuperación deshabilitada por defecto y configuración SMTP vacía; Spring no carga automáticamente dotenv del gateway. El envío anterior no utilizaba PASSWORD_RESET_URL, solo enviaba un token, ocultaba errores SMTP después del commit y descartaba silenciosamente trabajos si se llenaba la cola.
- **Corrección**: Gmail SMTP 587 con autenticación y STARTTLS obligatorio, validación de configuración/conexión al habilitar, HTML Agile Velocity + texto alternativo y enlace HTTPS confiable a `/login#reset-token=...`. Autocompletado y limpieza del fragmento, incluida sesión ya abierta.
- **Seguridad**: tokens aleatorios de 256 bits, hash SHA-256, 15 minutos, uso único con bloqueo PostgreSQL; límites por correo/IP y de reset. Cola uniforme antes de consultar cuentas; HTTP 202 solo confirma procesamiento aceptado. Fallos SMTP revierten tokens, se cuentan/registran sin datos sensibles y activan pausa global de 60 segundos. Deshabilitación/saturación: 503; límites: 429. Cola/límites en memoria por instancia, sin garantía durable, documentados.
- **ECC Verification Loop**: build Vite + Maven verify PASS; tipos/lint PASS (lint es tsc); **47/47 Java**, **6/6 Node** (5 casos y contenedor) y **3/3 Playwright Edge**. JaCoCo de las tres clases centrales: **122/127 líneas, 96,06 %**; global de suite focalizada **1089/4528, 24,05 %**, no comparable como regresión completa con el histórico.
- **PostgreSQL real aislado**: nuevo `scrum_recovery_isolated_20261204`, PostgreSQL 15, base `scrum_recovery_isolated`, puerto **55435**. Pruebas de contraseña nueva/vieja, token inválido/vencido/reutilizado/sustituido, concurrencia con un único éxito y rollback ante fallo SMTP. JavaMailSender interceptado para MIME: esto **no** demuestra entrega Gmail.
- **Navegador**: enlace sintético precarga token, elimina fragmento, no filtra token en URLs de red y permite enviar nueva clave; enlace inválido y sesión existente cubiertos. Diseño y optimizaciones existentes conservados; Lighthouse no se volvió a medir.
- **Entorno y evidencia**: se resolvieron el wrapper Maven en sandbox, JAR bloqueado y error de reporte OneDrive mediante Maven 3.9.6 y copia aislada. `.p0-verification/recovery-final.log` y `.p0-verification/recovery-build/target/site/jacoco/`. Al terminar, nuevo PostgreSQL y preview cerrados; `scrum_task_db` continuó detenido; servicios previos conservados.
- **Configuración y protocolo**: [RECUPERACION_PASSWORD_SMTP.md](RECUPERACION_PASSWORD_SMTP.md). Configurar Gmail remitente y contraseña de aplicación únicamente en `.env.local` local, cargar con `scripts/Import-LocalEnv.ps1` y reiniciar el backend nuevo. Se verificó que Git ignora los archivos locales de entorno.
- **Aceptación objetivo: NOT PERFORMED**. Pendientes credenciales Gmail y URL HTTPS real del frontend: recepción del correo, apertura desde otro dispositivo y recorrido real Gmail → túnel → nueva contraseña → login. No se declara envío ni recepción exitosa sin esa evidencia. El resto de pendientes de producción/SRS/SUS permanece.


## Actualización Gemini — 5 de diciembre de 2026

- Rama de trabajo: `feature/sprint-4-gemini-35-flash-lite`.
- Pruebas reales con `test-gemini.ps1` (API Key externa sin almacenar en repo):
  - `gemini-2.5-flash` y `gemini-2.5-flash-lite`: HTTP 404.
  - `gemini-3.5-flash-lite`: **PASS** en `generateContent` y `streamGenerateContent?alt=sse` (HTTP 200).
- Configuración confirmada en `application.yml` y `AiProperties.java`: `gemini-3.5-flash-lite` para `AI_MODEL_FAST` y `AI_MODEL_DEEP` (cubriendo modos `AUTO`, `FAST`, `DEEP`, `AGENT` y `TUTOR`), manteniendo Ollama y Groq como alternativas.
- Manejo de errores HTTP `400`, `401/403`, `404`, `429` y `503` en `GeminiProviderAdapter.java`.
- Verificación ECC Verification Loop:
  - Backend (`AiModuleTests`, `AuthSecurityTests`, `JwtSecurityTests`, `P1ContractTests`, `ProjectAuthorizationTests`): **49/49 PASS**.
  - Frontend (`npm run lint` y `npm run build`): **PASS**.


## Corrección funcional — Agile Velocity Pro («Explorar») — 5 de diciembre de 2026

- **Rama:** `feature/fix-agile-velocity-pro` (creada desde `main`, sin merge ni push).
- **Causa raíz:** En `src/components/AppShell.tsx` (líneas 424–450), el botón «Explorar» (y su equivalente compacto) ejecutaba `onNavigate('dashboard')` cuando no había `currentProject`, lo cual era un no-op estando en el Dashboard.
- **Solución:**
  - Creado [ExploreModal.tsx](file:///c:/Users/julia/OneDrive/Im%C3%A1genes/Desktop/PROYECTO%20SCRUM/Proyecto---Gestor-de-tareas-con-metodolog-a-Scrum/src/components/ExploreModal.tsx) (lazy-loaded en `src/App.tsx`, 2.00 kB gzip) con las 8 capacidades reales (Copiloto IA con Gemini, Gestión de proyectos Scrum, Product Backlog, Historias de usuario, Planificación de Sprints, Tablero Kanban, Métricas de rendimiento y Memoria/cuota IA), respetando roles (`ROLE_ADMINISTRADOR`, `ROLE_PRODUCT_OWNER`, `ROLE_SCRUM_MASTER`, `ROLE_DEVELOPER`), accesibilidad de teclado (`Modal` / `useDialogA11y`) y diseño responsive claro/oscuro.
  - Conectado `onOpenExploreModal` en `src/components/AppShell.tsx` y `src/App.tsx`.
  - No se detectaron otros botones con `onClick={() => {}}` sin acción en `src/components/`.
- **Verificación:**
  - `npm.cmd run lint` (`tsc --noEmit`): **PASS**.
  - `npm.cmd run build` (`vite build`): **PASS**.
  - `node --import tsx --test test/explore-modal.test.ts`: **3/3 PASS**.
- **Playwright E2E (`e2e-playwright/explore-modal.spec.ts` sobre `vite preview` / `dist/`):** **3/3 PASS** (`11.5s`): apertura desde barra lateral, 8 capacidades habilitadas, cierre con `Escape`, deshabilitación sin proyectos para `ROLE_DEVELOPER` y vista móvil `390x844` sin desbordamiento horizontal.


## Corrección crítica — Acceso del Administrador en producción — 5 de diciembre de 2026

- **Rama:** `feature/fix-production-admin-access` (creada desde `main`, sin merge ni push).
- **Causa raíz comprobada:**
  - `BootstrapAdminRunner.java` asignaba `role = Role.ROLE_ADMINISTRADOR` y `title = "Administrador"`, pero omitía `globalRole = "ADMIN"`, por lo que la columna `global_role` en PostgreSQL quedaba con el valor por defecto `"USER"`.
  - Además, `AuthService.java`, `AuthController.java` (`/me`) y `UserController.java` devolvían `user.getGlobalRole()` sin normalizar `role == Role.ROLE_ADMINISTRADOR`, provocando que el frontend recibiera `globalRole: "USER"` y evaluara `isAdmin = false`, cayendo al fallback `Enfoque: Developer` y ocultando el Panel Administrativo, la gestión de usuarios y la creación de proyectos (mientras la tarjeta inferior izquierda mostraba `user.title` = `"Administrador"`).
- **Solución:**
  - Añadido `User.resolveEffectiveGlobalRole()` en `User.java` (retorna `"ADMIN"` si `role == Role.ROLE_ADMINISTRADOR` o `"ADMIN".equalsIgnoreCase(globalRole)`, sin requerir migración ni modificar datos en Neon).
  - Aplicado en `AuthService.java`, `AuthController.java`, `UserController.java` y `BootstrapAdminRunner.java` (`admin.setGlobalRole("ADMIN")`).
  - Actualizado `ExploreModal.tsx` para reconocer tanto `'ADMIN'` como `'ROLE_ADMINISTRADOR'`.
- **Verificación (ECC Verification Loop):**
  - Backend (`BootstrapAdminRunnerTests`, `AuthSecurityTests`, `JwtSecurityTests`, `ProjectAuthorizationTests`, `P1ContractTests`): **45/45 PASS**.
  - Frontend (`npm run lint` y `npm run build`): **PASS**.
  - Playwright E2E (`e2e-playwright/explore-modal.spec.ts`): **3/3 PASS** (incluyendo `Enfoque: Administrador` y `Crear primer proyecto` con 0 proyectos).
- **Prueba adicional `resolveEffectiveGlobalRole` (`BootstrapAdminRunnerTests`):** **46/46 PASS** en suite de seguridad y contratos backend (`AuthSecurityTests` 12, `BootstrapAdminRunnerTests` 3, `JwtSecurityTests` 7, `P1ContractTests` 8, `ProjectAuthorizationTests` 16).


## Corrección del selector de perspectivas — 5 de diciembre de 2026

- **Rama:** `feature/fix-dashboard-role-perspectives` (creada desde `main`, sin merge ni push).
- **Diagnóstico:** El selector `Perspectiva` en `DashboardView.tsx` era únicamente visual (las autorizaciones reales siempre se validan en el backend con `@PreAuthorize` y `ProjectAuthorizationService`), pero mostraba las 4 opciones (`ADMIN`, `PRODUCT_OWNER`, `SCRUM_MASTER`, `DEVELOPER`) a cualquier usuario, permitía seleccionar perspectivas sin membresía real, usaba heurísticas por email/título y asignaba `DEVELOPER` por defecto a usuarios sin proyectos.
- **Solución en `DashboardView.tsx`:**
  - Calculado `allowedPerspectives` estrictamente desde `isAdmin` o las membresías reales (`project.myRole`) del usuario.
  - Eliminada la heurística por `email`/`title`.
  - Restablecimiento automático a `AUTO` si la perspectiva seleccionada deja de estar autorizada.
  - Usuarios estándar sin proyectos muestran `Enfoque: Vista General` sin atribuirles un rol Scrum que no poseen.
- **Verificación (ECC Verification Loop):**
  - `npm.cmd run lint` (`tsc --noEmit`) y `npm.cmd run build` (`vite build`): **PASS**.
  - Playwright `e2e-playwright/role-perspectives.spec.ts`: **3/3 PASS** (`3.5s`) — Admin (4 perspectivas), usuario estándar sin proyectos (`Vista General` sin selector) y usuario multi-proyecto (`PRODUCT_OWNER` + `DEVELOPER` únicamente).
  - `git -c core.safecrlf=false diff --check`: **PASS**.
- **Pruebas ampliadas (`e2e-playwright/role-perspectives.spec.ts` + backend):** **4/4 Playwright PASS** (Admin 4 perspectivas, usuario estándar sin proyectos `Vista General`, multi-proyecto `PO + Dev`, roles individuales `PO`, `SM`, `Dev` y rechazo de manipulación de `localStorage`) y **28/28 PASS** (`AuthSecurityTests` 12 + `ProjectAuthorizationTests` 16).
