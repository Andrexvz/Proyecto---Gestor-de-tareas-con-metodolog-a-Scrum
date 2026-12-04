# Preparación Render — Fase 0: control de secretos

Fecha: 4 de diciembre de 2026, America/Bogota.

## Estado: DETENIDA POR BLOQUEO DE SEGURIDAD

Esta es una entrega parcial de la Fase 0, no el cierre de la preparación integral ni una autorización de despliegue. Se aplica la orden del usuario de detenerse cuando una fase tenga bloqueos de seguridad.

## Acciones realizadas

- Retirada la credencial incrustada del remoto `origin`, sin imprimir su valor. URL local de fetch/push configurada como `https://github.com/Andrexvz/Proyecto---Gestor-de-tareas-con-metodolog-a-Scrum.git`. Eliminado cualquier `pushurl` local independiente para ese remoto. Validación de ausencia de userinfo: PASS.
- El usuario confirmó manualmente la revocación del token expuesto en GitHub. Esa confirmación no equivale a una comprobación contra la API; no se intentó autenticar con el token revocado.
- Preservados los 30 archivos pendientes de Sprint 4 en un snapshot local ignorado, con manifiesto SHA-256. No se hicieron stash, reset, checkout, commit ni cambios de rama.
- Auditoría heurística local de 294 archivos de texto versionados/no ignorados y de las adiciones del historial de 62 commits alcanzables desde las referencias locales. Resultados sin valores secretos.
- No se leyeron `.env.local` ni credenciales de procesos. Se excluyeron archivos ignorados, objetos Git inalcanzables y servicios externos. El análisis no garantiza ausencia absoluta de secretos.

## Hallazgos clasificados

| Ubicación | Hallazgo | Estado |
| --- | --- | --- |
| Configuración local Git, remoto origin | Credencial embebida en URL | Retirada; revocación confirmada por el usuario |
| `main:backend/src/main/resources/application.yml`, línea 13 | Contraseña PostgreSQL literal | Falta confirmar que no sigue en uso |
| `main:backend/src/main/resources/application.yml`, línea 29 | Secreto JWT fijo | Falta confirmar que no sigue en uso |
| `main:docker-compose.yml`, líneas 9 y 32 | Credenciales de PostgreSQL literales | Falta confirmar retiro/rotación en entornos que las usaron |
| Historial, `.env.example` | Valores simbólicos de ejemplo | Falso positivo; no se identificó una API key Gemini real en ese hallazgo |
| `OpenAiCompatibleProviderAdapter.java` | Asignación desde un resolvedor de configuración | Falso positivo |
| `test/p0-security-gateway.test.ts` | URL con credenciales sintéticas para prueba negativa | Fixture, no credencial de servicio |

Los valores históricos de base de datos y JWT ya no están como literales en los archivos de configuración actuales del árbol de trabajo, pero siguen en `main` y en el historial local. No se reescribió historial ni se promovieron los cambios. Eliminar un literal del código no revoca una credencial en uso.

## Bloqueo y punto de continuación

Se solicitó confirmar que la contraseña PostgreSQL y la clave JWT publicadas ya no se utilizan en entornos accesibles y que producción utilizará valores nuevos. No se pide enviar ningún secreto. No se tocará la base principal para verificarlo o rotarlo.

Respuesta del usuario: **«No está confirmado; detener la preparación aquí»**. Se detuvo el trabajo por esa instrucción explícita. No continuar hasta que el usuario resuelva el bloqueo y solicite reanudar.

Pendiente completar dentro de Fase 0, después de resolver el bloqueo:

1. Separar datos/cuentas demo del arranque de producción, preservando la integridad de los changesets Liquibase existentes.
2. Implementar y probar creación segura del administrador inicial, sin contraseña por defecto ni elevación implícita de una cuenta existente.
3. Verificar las protecciones de producción en PostgreSQL aislado.
4. Cerrar la Fase 0 antes de iniciar backend Render, Brevo, Groq, frontend y CI/backups.

No se configuraron variables nuevas en Render. La tabla definitiva depende de implementar las fases siguientes; especialmente el proveedor HTTPS de correo aún no existe y no se debe habilitar el SMTP actual en Render Free.

## ECC Verification Loop y controles de promoción

Se leyeron `verification-loop/SKILL.md` y `git-workflow/SKILL.md` de ECC. Los controles de Safe Promotion aplicados son: inventario previo, snapshot/manifiesto, rama existente preservada, auditoría saneada y bloqueo explícito de promociones. No se presupone una skill independiente de Safe Promotion instalada.

| Comprobación | Resultado |
| --- | --- |
| Remoto fetch y push sin credencial | PASS |
| Revocación token GitHub | Confirmación manual del usuario |
| Snapshot de cambios previos | PASS: los 30 archivos originales conservan exactamente su SHA-256 al cierre |
| `git diff --check` | PASS |
| Auditoría local de secretos | Ejecutada; bloqueo histórico identificado |
| Build / tipos / lint / Maven / Node / Playwright | NO EJECUTADOS en esta fase; no hay cambios de código funcional |
| Docker 512 MB / migraciones / proveedores externos | NO EJECUTADOS; fases posteriores bloqueadas |
| Aceptación de producción | NO VERIFICADA |

La auditoría usó un escáner heurístico local, no gitleaks ni un análisis completo de dependencias. Un intento auxiliar de clasificación con `node -e` falló por quoting de PowerShell; la clasificación se repitió correctamente mediante un script local. No se oculta ese intento fallido ni se presenta como una prueba funcional.

## Archivos y evidencia

- Cambio operativo: `.git/config`, únicamente URL/configuración de `origin`; no versionado.
- Documento nuevo: este informe.
- Evidencia ignorada: `.p0-verification/production-phase0/baseline.json`, `snapshot/`, `audit-redacted.json`, `audit.cjs` y `classify.cjs`.
- El snapshot no incluye `.env.local` ni la configuración Git anterior con el token.

Sin operaciones remotas, despliegues, compras, cambios de servicios, cambios del SRS ni accesos a bases de datos en esta fase.
