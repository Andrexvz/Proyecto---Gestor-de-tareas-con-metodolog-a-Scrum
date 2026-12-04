# Informe Sprint 4 — Fase 1: Seguridad (P0)

Fecha: 1 de diciembre de 2026, America/Bogota.

## Resultado y límites

Correcciones P0 implementadas con verificación local satisfactoria: 46/46 pruebas Java; 108/109 pruebas TypeScript aprobadas, ninguna fallida y una omitida por proveedor IA; 5/5 pruebas del gateway P0. Build React, tipos TypeScript, empaquetado Spring y diff sin errores. Integración real HTTP → Spring Boot → PostgreSQL 15 ejecutada en una base nueva y aislada.

No se declara certificada la seguridad completa ni listo un despliegue. Siguen pendientes la validación formal contra el SRS 2.0, la rotación operativa de secretos históricos, la entrega real SMTP, la prueba condicional con proveedor IA y la aceptación del perfil prod. No se midió cobertura; no se afirma alcanzar el objetivo del 80% de ECC. P1 no se inició.

## 1. Estado inicial y final del repositorio

Se continuó el árbol existente sin reiniciar ni descartar cambios. La ubicación actual es `C:/Users/julia/OneDrive/Imágenes/Desktop/PROYECTO SCRUM/Proyecto---Gestor-de-tareas-con-metodolog-a-Scrum` (la ruta anterior dejó de existir). Al inicio de P0 el árbol estaba limpio en main; al retomar ya contenía cambios P0 sin commit. Al cierre de esta ejecución conserva esos cambios más las correcciones verificadas, todavía sin commit.

Rama `feature/sprint-4-security-hardening`, HEAD `0474b85`. Ramas protegidas intactas: main `adf1ca6`, dev `0474b85`, qa `281e2ad`. No hubo merges, pushes, promociones ni despliegues.

## 2. Restauración y flujo seguro

Respaldos locales existentes: `backup/sprint-4-main-before-p0`, `backup/sprint-4-dev-before-p0`, `backup/sprint-4-qa-before-p0`. Base dev elegida porque las tres ramas protegidas tenían el mismo contenido. Los respaldos conservan el estado previo; los cambios actuales se revisan con git diff. No se ejecutaron comandos destructivos ni se reescribió el historial.

ECC: skill `C:/Users/julia/.gemini/config/plugins/ecc/skills/verification-loop/SKILL.md`, ya identificada junto con git-workflow. Se aplicaron comprobaciones mediante herramientas Codex; no se supuso que los hooks o comandos slash de Gemini estuvieran disponibles. Safe Promotion se aplicó mediante respaldos, rama independiente, verificación y ausencia de promociones no autorizadas.

## 3. Causa raíz de los errores Mockito

Las dos líneas anteriores 153 y 233 invocaban `member(...)` dentro de `thenReturn(List.of(...))`. El helper ejecuta otro `when(...).thenReturn(...)`. Mockito veía un segundo stubbing mientras el primero seguía abierto y lanzaba UnfinishedStubbingException.

La solución evalúa primero `ProjectMembership ownMembership = member(...)` y después configura el retorno exterior. Se conservaron las 15 pruebas y todas sus aserciones. Primero se ejecutó exclusivamente ProjectAuthorizationTests: 15 aprobadas. Después se ejecutó Maven completo: 46 aprobadas. No se desactivaron verificaciones de seguridad ni se introdujeron stubs lenient para ocultar el error.

## 4. Correcciones de seguridad conservadas y verificadas

- Registro público fuerza ROLE_USER. La provisión administrativa mantiene su comprobación de autoridad y no emite una sesión para suplantar al usuario creado.
- Las autoridades globales ya no agregan roles de todas las membresías. ProjectAuthorizationService verifica actor y membresía del proyecto solicitado; los servicios de recursos y relaciones cruzadas aplican esos controles.
- Recuperación con respuesta genérica, sin devToken HTTP, tokens aleatorios con hash, expiración y consumo controlado. Entrega SMTP deshabilitada sin configuración explícita.
- JWT con secreto externo, validación y revocación persistente; logout invalidado en una nueva petición real. La versión de credencial obliga a iniciar sesión de nuevo con tokens antiguos incompatibles.
- Configuración DB/JWT/CORS parametrizada, perfiles dev/prod, Swagger restringido y Actuator limitado a salud sin componentes internos.
- Gateway sin fallback silencioso a JSON; activación de almacenamiento local prohibida en producción. Preferencias/conversaciones IA requieren repositorios PostgreSQL. No se borraron archivos JSON existentes.
- Adjuntos limitados: 5 MB por archivo, 6 MB por petición; ZIP limitado a 256 entradas, 2 MB por entrada y 12 MB total descomprimido. La existencia de estos límites se revisó en código; no se presenta la suite como una batería exhaustiva contra todas las variantes ZIP maliciosas.
- Claves IA permanecen en backend; se retiró su inyección desde Vite. Ollama local conserva su configuración, sin requerir una API externa.

## 5. Fallos adicionales detectados por Verification Loop

1. `Buffer<ArrayBufferLike>` no satisfacía BodyInit de fetch: se copia a Uint8Array con ArrayBuffer propio. Sin casts que oculten el error y conservando bytes y límites.
2. Spring fallaba realmente al arrancar: el proxy JDK de SmtpPasswordResetDelivery no exponía el listener deliver. `@EnableAsync(proxyTargetClass = true)` permite invocarlo mediante proxy de clase. El arranque real posterior pasó.
3. Actuator marcaba DOWN al probar SMTP deshabilitado. El indicador mail ahora sigue PASSWORD_RESET_ENABLED; salud pasó con el resto de indicadores activos.
4. La sanitización de IllegalArgumentException ocultaba un mensaje de validación legítimo. SprintController usa BusinessRuleException para errores públicos controlados de IDs; los errores internos siguen saneados.
5. Las pruebas heredadas suponían una contraseña distinta al seed limpio y un ID fijo de desarrollador. Se añadió TEST_PASSWORD y se usa el ID del usuario autenticado, conservando todas las aserciones.
6. El seed de migraciones no crea membresías. En la base aislada se prepararon por API administrativa las membresías PO/SM/DEV para los usuarios seed. No se amplió autorización en producción para compensarlo.
7. Pruebas heredadas escriben un JSON compartido y pueden competir. Se ejecutaron secuencialmente en copia nueva sin datos previos. Los JSON reales del repositorio no fueron utilizados.
8. Se corrigieron nombres de variables en .env.example para coincidir con el gateway: SPRING_BACKEND_URL y USE_LOCAL_STORE. Se retiró un import de validación sin uso.

## 6. Resultados reproducibles

| Verificación | Resultado final |
|---|---|
| Maven, `-Dtest=ProjectAuthorizationTests test` | 15/15, sin fallos ni errores |
| Maven, `verify` | 46/46, sin omitidas; JAR empaquetado |
| `npm.cmd run build` | PASS, Vite 8.3.8 |
| `npm.cmd run lint` | PASS, tsc --noEmit; no existe linter independiente configurado |
| 14 archivos originales TS, secuencialmente | 109 pruebas: 108 aprobadas, 0 fallidas, 1 omitida |
| `node --import tsx --test test/p0-security-gateway.test.ts` | 5/5 |
| `scripts/verify-p0-http.mjs` | PASS con PostgreSQL real |
| `git -c core.safecrlf=false diff --check` | PASS |
| Cobertura | No medida; objetivo ECC no verificado |
| Aceptación prod/servidor | No realizada; fuera del despliegue autorizado |

La advertencia JVM sobre class sharing procede de la instrumentación de Mockito; no es error de compilación y no se ocultó. Los avisos Git LF/CRLF describen la conversión local de finales de línea; diff --check no encontró errores de espacios.

Evidencia resumida sin secretos: `EVIDENCIA_VERIFICACION_P0.txt` y `EVIDENCIA_POSTGRESQL_P0.txt`. Logs detallados locales: `.p0-verification/maven-results.log`, `typescript-final.log`, `gateway-results.log`, `backend.log`. Surefire: `backend/target/surefire-reports`. Los artefactos temporales están ignorados por Git.

Para repetir Maven desde backend: `mvnw.cmd -Dtest=ProjectAuthorizationTests test`, después `mvnw.cmd verify`. En esta máquina se usó Maven 3.9.6 existente con `-Dmaven.repo.local=C:/Users/julia/.m2/repository`. Para TS, copiar src/server/test/package.json/tsconfig.json a un directorio de prueba nuevo bajo el repo, sin data, configurar TEST_PASSWORD para su seed y ejecutar `node --import tsx --test --test-concurrency=1` con los 14 archivos de la suite. Mantener API y gateway conectados exclusivamente a la base aislada. No ejecutar estas pruebas mutables contra la base principal.

El smoke requiere `P0_API_BASE=http://127.0.0.1:8080/api/v1` y comprobar previamente que ese backend apunta a la base aislada. Crea un usuario ficticio único; no borra registros. Comprueba registro sin privilegios, login, globalRole USER en /me, denegación administrativa, IDOR, autenticación ausente/incorrecta, recuperación genérica, logout revocado y salud mínima.

## 7. PostgreSQL e integridad

Se localizó Docker en AppData/Local/Programs/DockerDesktop. Se creó `scrum_p0_isolated_20261201`, imagen postgres:15-alpine, base `scrum_p0_isolated`, puerto loopback 55432, credencial aleatoria y almacenamiento independiente. No usa postgres_data ni scrum_manager_db. Liquibase aplicó 27 changesets y Hibernate validó el esquema; se verificaron filas reales de revoked_jwt_tokens tras logout.

Las migraciones 001–004 no cambiaron. 005 y 006 son aditivas (revocación y preferencias IA). El contenedor de pruebas quedó detenido, con su almacenamiento preservado. Se detuvieron solo los procesos Java/Node creados para esta verificación. `scrum_task_db` permaneció detenido durante todo el trabajo. No se ejecutó down -v ni eliminación de tablas/volúmenes. No se consultaron ni actualizaron los conteos de producción; los números de la auditoría anterior siguen sin validar.

## 8. Secretos históricos y rotación pendiente

La búsqueda histórica encontró credenciales por defecto versionadas: commit `98f3068` en backend/pom.xml y `c297b9a` en application.yml y docker-compose.yml. No se reprodujeron sus valores. Los archivos activos de configuración están parametrizados; eso no elimina versiones previas ni rota credenciales existentes.

Antes de promoción: generar un nuevo JWT_SECRET aleatorio (al menos 32 bytes codificados Base64), cambiar la contraseña PostgreSQL en el servidor y coordinar las variables de clientes, y rotar contraseñas seed/demo. Cambiar DB_PASSWORD en Compose por sí solo no cambia la contraseña dentro de un volumen ya inicializado. Revisar y revocar claves de proveedores si el propietario confirma exposición. La búsqueda acotada no certifica ausencia total de secretos en todo el historial. No se reescribió Git ni se cambiaron credenciales de la base principal.

## 9. SRS y riesgos pendientes

El usuario confirmó que SRS 2.0 no está disponible. Se mantuvieron los permisos legítimos existentes al restringirlos por proyecto, con PRD/documentación como referencias provisionales. Diferencias PRD/implementación sobre creación de proyectos por PO, cierre de sprints y roles Kanban deben contrastarse con SRS; no se resolvieron redefiniendo reglas.

Pendientes explícitos: validación formal SRS; rotación de credenciales; SMTP real con TLS y prueba de entrega; IA real/streaming con proveedor configurado (una prueba omitida); cobertura medible; pruebas más amplias de archivos comprimidos; comprobación del perfil prod y migraciones sobre una copia representativa de la base existente. El arranque desde base limpia no demuestra por sí solo una actualización sin incidencias de todos los datos históricos.

## 10. Estado Sprint 4 y siguiente paso

P0 tiene comprobaciones locales aprobadas, pero su cierre definitivo queda sujeto a revisión de estas limitaciones y los pendientes operativos. No se asignan porcentajes ni se declara el MVP comercial completo. Antes de autorizar P1, revisar este informe y priorizar la aceptación de P0 (perfil prod, cobertura, adjuntos y rotación). Mantener el SRS pendiente sin inventar su contenido.

Plan posterior sin implementación: P1 alinear DTO/notificaciones/métricas y errores funcionales; P2 accesibilidad/usabilidad con participantes reales; P3 ampliar pruebas y trazabilidad; P4 preparar despliegue privado, HTTPS, backups y rollback antes de cualquier contratación/publicación; P5 manuales, evidencias y sustentación de 30 minutos. Ninguna promoción ni despliegue se ejecutó.

## 11. Inventario de archivos

El inventario exacto de cambios y archivos nuevos se adjunta en `ARCHIVOS_MODIFICADOS_P0.txt`, generado desde Git. Incluye los cambios heredados y los de esta continuación; no implica que todos se hayan creado en esta ejecución.