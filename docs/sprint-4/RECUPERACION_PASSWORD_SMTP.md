# Recuperación real de contraseñas — 4 de diciembre de 2026

## Diagnóstico y alcance

El starter `spring-boot-starter-mail` ya estaba instalado. Había una implementación con `JavaMailSender`, pero `PASSWORD_RESET_ENABLED` era falso por defecto, SMTP_HOST y credenciales estaban vacíos en el ejemplo, y no se encontró un archivo local de entorno en el repositorio. Spring no importa automáticamente el archivo dotenv del gateway. No se inspeccionaron ni publicaron credenciales del proceso que estaba abierto.

El flujo anterior devolvía una respuesta genérica aun estando desactivado, enviaba solo un token en texto y no utilizaba PASSWORD_RESET_URL. Los errores SMTP se capturaban después del commit, conservando tokens de correos fallidos; la cola podía descartar trabajos silenciosamente. Los límites existentes del gateway correspondían al modo JSON local, no protegían directamente estos endpoints Spring.

Perfil por defecto: `dev`; confirmado en el arranque de las pruebas actuales. `application-prod.yml` exige DB_URL/DB_USERNAME/DB_PASSWORD y CORS explícitos; mantiene la misma configuración SMTP y exige URL de recuperación. No se declara que el proceso anterior ni un despliegue prod ya estén usando esta versión.

## Implementación

- Gmail por defecto: smtp.gmail.com:587, autenticación, STARTTLS habilitado y obligatorio, verificación del nombre del certificado y timeouts de 5 segundos. Al habilitar recuperación, se comprueba la conexión SMTP durante el arranque; faltas de configuración impiden arrancar.
- Correo MIME UTF-8 con diseño Agile Velocity, botón, enlace alternativo, caducidad y texto plano; sin imágenes remotas ni seguimiento.
- URL HTTPS confiable configurada por operador, terminada en `/login`, sin usuario, query ni fragmento. Nunca se obtiene de Host ni de cabeceras reenviadas. El token se añade como `#reset-token=...`: no viaja en las peticiones GET ni en Referer. La UI lo toma en memoria, limpia la URL y abre el formulario, incluso si había sesión abierta.
- Se conservan 32 bytes criptográficamente aleatorios, hash SHA-256 en PostgreSQL, caducidad de 15 minutos, bloqueo transaccional y consumo único. Un nuevo envío invalida los anteriores; un fallo SMTP revierte esa transacción, preservando el token anterior.
- HTTP `202` significa **solicitud aceptada para procesamiento**, nunca correo entregado. Tanto direcciones conocidas como desconocidas entran en la misma cola antes de buscar la cuenta. Servicio deshabilitado, cola llena o circuito temporalmente abierto producen `503` genérico.
- Error de procesamiento: contador interno `password.recovery.failed`, advertencia fija sin excepción/dirección/token y pausa global de nuevas solicitudes durante 60 segundos. `password.recovery.processed` cuenta solicitudes procesadas, **no** correos entregados. No se publica un endpoint para consultar el estado de una dirección.
- Límites de 15 minutos: 5 solicitudes por correo normalizado (clave hasheada), 20 por IP de conexión y 30 intentos de reset por IP. Exceso: `429`. Mapa limitado a 10.000 claves, cola a 100 trabajos y máximo 2 workers. No se confía en X-Forwarded-For del cliente.
- Cola y límites son locales a una instancia y se pierden al reiniciar. Un cierre abrupto puede perder solicitudes aceptadas: no es una cola durable. Detrás del gateway, las IP de conexión pueden agrupar usuarios y el límite es conservador. Para múltiples réplicas se necesita coordinación compartida. SMTP y PostgreSQL no constituyen una transacción distribuida: un fallo de commit posterior a la aceptación SMTP puede dejar un enlace inutilizable; solicitar otro.

## Configuración local, sin compartir secretos

1. Copia `.env.example` a **`.env.local` en la raíz del repositorio** y edítalo solo en VS Code. No introduzcas credenciales en el chat, código, VITE_*, capturas ni argumentos de comandos.
2. En tu cuenta Google habilita verificación en dos pasos y crea una contraseña de aplicación para Agile Velocity. Usa esa contraseña, no la de inicio de sesión. La opción puede estar restringida por la cuenta/organización. [Ayuda oficial de Google](https://support.google.com/accounts/answer/185833?hl=es).
3. Configura localmente:

| Variable | Valor |
| --- | --- |
| SMTP_HOST | smtp.gmail.com |
| SMTP_PORT | 587 |
| SMTP_USERNAME | Tu dirección Gmail completa |
| SMTP_PASSWORD | Contraseña de aplicación de Google, sin espacios de presentación |
| PASSWORD_RESET_FROM | La misma dirección Gmail |
| PASSWORD_RESET_ENABLED | true |
| PASSWORD_RESET_URL | https://HOST-DEL-TUNEL-DEL-FRONTEND/login |
| CORS_ALLOWED_ORIGINS | Origen HTTPS exacto del frontend, más los orígenes locales necesarios separados por coma |
| USE_LOCAL_STORE | false |
| SPRING_PROFILES_ACTIVE | dev para esta prueba aislada |

Usa el túnel del **frontend/gateway**, no el puerto Spring. El host debe estar bajo tu control y ser accesible desde el otro dispositivo. Si cambia la URL del túnel, actualiza ambas variables y reinicia Spring. No se abrió ni publicó un túnel durante esta implementación.

4. En cada terminal que arranque Spring o el gateway, desde la raíz:

```powershell
. ./scripts/Import-LocalEnv.ps1
```

El importador solo establece variables del proceso, no ejecuta valores ni los imprime. Cambiar el archivo no cambia un proceso Java que ya estaba arrancado. Para iniciar con VS Code Java Debugger, configura su `envFile` con `${workspaceFolder}/.env.local` (si la carpeta abierta es la raíz del repositorio) o reinicia desde la terminal que importó las variables.

5. **No uses los defaults de base de datos del ejemplo para estas pruebas.** Se creó `scrum_recovery_isolated_20261204`, PostgreSQL 15, base `scrum_recovery_isolated`, usuario `recovery_test`, bind `127.0.0.1:55435`. Quedó detenido al terminar. Su contraseña aleatoria está solo en `.p0-verification/recovery-db-password`, ignorado por Git. Después de iniciar exclusivamente ese contenedor, sobrescribe las variables en la terminal del backend sin imprimir secretos:

```powershell
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:55435/scrum_recovery_isolated'
$env:DB_USERNAME = 'recovery_test'
$env:DB_PASSWORD = [IO.File]::ReadAllText((Join-Path (Get-Location) '.p0-verification/recovery-db-password'))
$env:SERVER_PORT = '8081'
$jwtBytes = New-Object byte[] 64
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($jwtBytes)
$rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($jwtBytes)
java -jar .p0-verification/recovery-build/target/scrum-backend-1.0.0.jar
```

El JAR indicado es la copia verificada de esta tarea. Para ejecuciones futuras recompila el código vigente. No ejecutes `docker compose up`: ese compose incluye la base principal.

6. En otra terminal, importa el mismo entorno y dirige un gateway separado al backend de prueba:

```powershell
$env:SPRING_BACKEND_URL = 'http://127.0.0.1:8081'
$env:PORT = '3001'
npm.cmd run start:prod
```

Expón el frontend de prueba en el puerto 3001 mediante Dev Tunnels y configura su HTTPS exacto en PASSWORD_RESET_URL. Conserva el puerto 8081 sin exposición pública. Revisa que el gateway realmente anuncie 3001 antes de abrir el túnel.

`.gitignore` ya excluye `.env*` salvo `.env.example`; se comprobó `.env.local`, `backend/.env.local` y `.env.production`. No se agregaron secretos reales ni se modificó SRS 2.0/base principal. No hubo commit, merge ni push.

## Resultados reales — ECC Verification Loop

| Fase | Resultado |
| --- | --- |
| Build | PASS: Vite y Maven verify/empaquetado en copia aislada |
| Types | PASS: tsc --noEmit |
| Lint | PASS: npm run lint ejecuta el mismo tsc; no hay linter independiente |
| Tests | PASS: 47 Java, 6 Node (5 casos más el contenedor de suite), 3 Playwright Edge |
| Coverage | JaCoCo 0.8.12: clases AuthService, PasswordRecoveryRequests y SmtpPasswordResetDelivery: 122/127 líneas, 96,06 %. Global de esta suite focalizada: 1089/4528, 24,05 %; no sustituye la regresión global histórica |
| Security | PASS para el alcance ejecutado: no enumeración por respuesta/cola, hash, expiración, uso único, concurrencia, límites, URL confiable, fallo SMTP saneado, rollback, secretos ignorados |
| Diff | PASS: diff --check y revisión de archivos del cambio; cambios previos conservados |
| Target Gmail/Dev Tunnels | **NOT PERFORMED**: faltan credenciales locales y URL real; no se simula recepción |

Las 47 Java se distribuyen en AuthSecurityTests (12), P1ContractTests (8), ProjectAuthorizationTests (16), PasswordRecoveryRequestsTests (4), PasswordRecoveryPostgresTests (5) y SmtpPasswordResetDeliveryTests (2).

PostgreSQL real aislado: cambio + login con clave nueva, rechazo de clave antigua, tokens inválidos/vencidos/reutilizados/sustituidos y dos resets concurrentes con exactamente un éxito. MIME y envío están interceptados con JavaMailSender de prueba; **no equivalen a envío Gmail real**. También se ejecutó un intento real de conexión SMTP local a puerto cerrado, verificando error saneado.

Navegador Edge: token sintético precargado, fragmento eliminado, token ausente de URLs de red, submit correcto, fragmento inválido y sesión previa. No se guardaron trazas con tokens. Se preservaron los estilos y las optimizaciones de fuentes, compresión, caché y precarga existentes; Lighthouse no se volvió a medir.

Incidencias del entorno resueltas: wrapper Maven no arrancó en sandbox; se usó Maven 3.9.6 instalado. El JAR existente estaba bloqueado y JaCoCo encontró un error de proveedor OneDrive; se empaquetó y midió desde `.p0-verification/recovery-build`. tsx falló inicialmente con uv_os_get_passwd/ENOMEM del sandbox y pasó al ejecutarse fuera de él. No se presentan los intentos fallidos como resultados aprobados.

Evidencia local ignorada: `.p0-verification/recovery-final.log` y `.p0-verification/recovery-build/target/site/jacoco/`. La suite final de Java terminó con BUILD SUCCESS, 0 fallos/errores/omitidas. Servicios anteriores conservados; solo se cerraron el preview y PostgreSQL creados para esta tarea.

## Aceptación pendiente cuando configures Gmail

1. Arrancar el backend nuevo con credenciales y URL configuradas; confirmar que no falla la comprobación SMTP.
2. Crear una cuenta de prueba con un correo que controles en la base aislada y solicitar recuperación desde la UI.
3. Confirmar recepción real (incluido spam), remitente, asunto, diseño y URL HTTPS del túnel. HTTP 202 no prueba recepción.
4. Abrir el correo en otro dispositivo autorizado a acceder al túnel; comprobar token automático y establecer nueva contraseña.
5. Iniciar sesión con la nueva clave; verificar rechazo de la antigua y del enlace reutilizado. Repetir con enlace vencido tras 15 minutos.
6. Registrar fecha, resultado y dispositivo sin copiar token, contraseña ni enlace completo. Mantener esta aceptación pendiente hasta ejecutarla.

Referencia técnica: [Gmail SMTP y STARTTLS en 587](https://developers.google.com/workspace/gmail/imap/imap-smtp) y [configuración JavaMailSender de Spring Boot](https://docs.spring.io/spring-boot/reference/io/email.html).
