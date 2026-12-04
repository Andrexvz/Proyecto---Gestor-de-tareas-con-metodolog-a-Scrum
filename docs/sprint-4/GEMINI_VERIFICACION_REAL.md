# Gemini: verificación real y promoción pendiente

Fecha: 2026-12-04. Estado: **NO GO**. Este documento es evidencia parcial, no un certificado de funcionamiento.

## Corrección preparada tras la prueba del usuario

El usuario confirmó HTTP 200 y marcador correcto para `gemini-3.5-flash-lite`, tanto en generateContent como en streamGenerateContent. Se adopta ese modelo por su confirmación explícita. **Discrepancia pendiente:** el archivo local `.p0-verification/gemini-live/report.json`, con fecha `2026-12-04T21:17:32.3845707Z`, contiene ListModels HTTP 400, catálogo incompleto y ninguna generación. No se sustituye ni se presenta este informe como exitoso. Se solicitó la ruta del informe exitoso.

La causa operativa abordada es la selección de un modelo antiguo no disponible para la petición reportada. El mensaje se origina en el 404 del proveedor, no en una ruta del frontend. El endpoint predeterminado tiene la estructura correcta. No está demostrada aún la razón exacta del rechazo de Google para esta cuenta (disponibilidad del modelo frente a sobrescritura del endpoint/modelo); la aceptación publicada sigue siendo obligatoria.

Cambios:

- `AiProperties.java`, `application.yml` y `application-prod.yml`: ambas rutas Gemini usan `gemini-3.5-flash-lite`. AUTO, FAST, DEEP, AGENT, TUTOR y DOCUMENTS quedan cubiertos sin alterar las reglas de Ollama/Groq.
- `render.yaml`: declara explícitamente `AI_MODEL_FAST`, `AI_MODEL_DEEP` y `GEMINI_BASE_URL`.
- `GeminiProductionConfiguration.java`: valida las propiedades efectivas enlazadas por Spring en perfil prod cuando se selecciona Gemini. Rechaza modelos o endpoint distintos, sin imprimir sus valores. Una sobrescritura incompatible impide arrancar la nueva instancia; no se admite silenciosamente ni se activa otro proveedor.
- `AiModelRouter.java`: no reintenta errores permanentes de modelo, autenticación o petición.
- `GeminiProviderAdapter.java`: rechaza respuestas vacías, excluye partes de pensamiento, cierra streams de error y no completa streams cancelados.
- `GeminiRecoveryTests.java`: contratos HTTP locales, configuración Spring de producción y regresiones de proveedores. No simulan evidencia de producción.
- `scripts/verify-gemini-production.mjs`: aceptación real con Edge temporal, inicio de sesión manual y seis modos; verifica proveedor/modelo, SSE, respuesta visible, marcador único, ausencia de error y ausencia de caché/determinismo. No registra sesiones, tokens, capturas ni respuestas completas. Usa chat temporal y no confirma acciones del agente.

### Verificación local ejecutada tras los cambios

| Control ECC | Evidencia |
| --- | --- |
| Compilación Java y contratos | 20 pruebas: AiModuleTests 6 + GeminiRecoveryTests 14; 0 fallos/errores/omitidas |
| Empaquetado Spring Boot | PASS en `.p0-verification/gemini-build`, copia aislada de pom/src; el primer intento en backend/target falló al renombrar un JAR bloqueado |
| Frontend Vite | `npm.cmd run build`: PASS |
| Tipos/lint del proyecto | `npm.cmd run lint` (`tsc --noEmit`): PASS |
| Regresión UI Node | `node --import tsx --test test/ui-components.test.ts`: 10 PASS |
| Cobertura | No medida; no se declara umbral alcanzado |
| PostgreSQL/integración persistente | No ejecutada en esta corrección; no se accedió a ninguna base |
| Dependencias | Sin cambios de dependencias; no se declara auditoría completa de vulnerabilidades |

Las restricciones iniciales del sandbox impidieron acceso a un artefacto Maven y la consulta de usuario de Windows por tsx. Los reintentos autorizados fuera de esa restricción completaron las pruebas. El empaquetado aislado evitó borrar o reemplazar artefactos locales en uso.

### Variables exactas de IA en Render

| KEY | VALUE |
| --- | --- |
| `AI_PROVIDER` | `gemini` |
| `GEMINI_BASE_URL` | `https://generativelanguage.googleapis.com/v1beta` |
| `AI_MODEL_FAST` | `gemini-3.5-flash-lite` |
| `AI_MODEL_DEEP` | `gemini-3.5-flash-lite` |
| `GEMINI_API_KEY` | Conservar el secreto existente validado; nunca incluirlo en Git |
| `SPRING_PROFILES_ACTIVE` | `prod` (ya existente) |

Render conserva variables omitidas del Blueprint; una sincronización aplica las declaradas. No se ha leído su panel privado. Además de las variables anteriores, pueden existir propiedades equivalentes `AGILE_AI_GEMINIMODELFAST`, `AGILE_AI_GEMINIMODELDEEP`, `AGILE_AI_GEMINIBASEURL`, `SPRING_APPLICATION_JSON` o argumentos JVM/Spring. La validación comprueba el resultado efectivo, sin volcar secretos. [Referencia oficial](https://render.com/docs/blueprint-spec).

URLs confirmadas mediante metadatos públicos de despliegue de GitHub:

- Frontend: https://agile-velocity-frontend.onrender.com
- Backend: https://agile-velocity-backend.onrender.com
- Antes de la promoción: ambos despliegues de `dab9fb4` figuran como `success`. Esto no acredita todavía el nuevo despliegue ni una respuesta de IA.

La cuenta Free Tier fue confirmada por el usuario. No se habilita facturación, no se cambian planes ni se usan servicios de pago. Las cuotas gratuitas pueden producir HTTP 429; no hay disponibilidad ilimitada garantizada.

---

## Registro de la preparación anterior

## Restauración y alcance

- Base local: `dab9fb45fb1ced6f295a18df59fcfff473513993`, indicada por el usuario como desplegada.
- Restauración: rama `backup/gemini-before-fix-20261204` en ese commit.
- Trabajo: `feature/gemini-verified-recovery`. Árbol limpio antes de preparar el diagnóstico.
- No se modificaron PostgreSQL, JWT, autenticación, Brevo ni SRS. No hubo commit, push, promoción o despliegue durante esta preparación.
- Se consultaron ECC Verification Loop y Git Workflow locales. No se encontró una skill independiente Safe Promotion Workflow; se mantienen las puertas de evidencia, restauración y promoción secuencial autorizadas por el usuario.

## Hallazgos comprobados en el código

1. `application.yml` usa `AI_MODEL_FAST` y `AI_MODEL_DEEP`, ambos con valor predeterminado `gemini-2.5-flash`. `AiProperties.java` conserva además un valor predeterminado profundo distinto: `gemini-2.5-pro`.
2. El adaptador construye `/v1beta/models/{modelo}:generateContent` y `:streamGenerateContent?alt=sse`, usando `x-goog-api-key` como cabecera. Con los valores predeterminados, la estructura del endpoint es coherente con la API.
3. El mensaje reportado corresponde al HTTP 404 recibido del proveedor; el backend lo transforma en `AI_MODEL_NOT_FOUND` con HTTP 502. No implica por sí solo un 404 del controlador local.
4. `GEMINI_BASE_URL`, `AI_MODEL_FAST` y `AI_MODEL_DEEP` pueden cambiar la petición efectiva. `application-prod.yml` no define sustituciones de modelos; `render.yaml` declara `AI_PROVIDER=gemini` pero no fija esos tres valores. **No se ha inspeccionado el dashboard ni los grupos de variables de Render**: el YAML no acredita su ausencia allí. También deben revisarse propiedades Spring equivalentes y argumentos de arranque.
5. El router reserva el modelo profundo para DEEP explícito, incluso cuando AUTO resuelve DEEP o DOCUMENTS. Esto procede de la política local de Ollama y debe evaluarse por proveedor.
6. El adaptador puede completar un stream vacío, no entrega las métricas de streaming y el router puede reintentar errores permanentes del proveedor. Son hallazgos adicionales, no causas demostradas del 404.

## Hipótesis del 404 y candidatos

La [documentación oficial de retiradas](https://aistudio.google.com/docs/deprecations) marca los modelos 2.5 Flash/Pro como obsoletos y describe su transición. Esto respalda investigar disponibilidad o elegibilidad del modelo antiguo; no basta para atribuir definitivamente el error de esta cuenta. Faltan ListModels/GetModel con la clave real y la configuración efectiva de Render.

La [tarifa oficial](https://aistudio.google.com/docs/pricing) ofrece Standard Free Tier para `gemini-3.5-flash-lite` y `gemini-3.8-flash`. Son **candidatos**, no modelos seleccionados o verificados. ListModels no certifica el nivel de facturación, las cuotas disponibles ni la calidad de respuesta. No se habilitará facturación ni se cambiarán modelos por conjetura.

## Prueba real preparada

Desde la raíz del repositorio, únicamente con un proyecto confirmado como Free Tier sin facturación habilitada:

```powershell
powershell -NoProfile -File .\scripts\Test-GeminiLive.ps1 -FreeTierConfirmed
```

La clave se introduce mediante `Read-Host -AsSecureString`. No se lee de archivos ni se pasa por argumentos. Se transmite exclusivamente como cabecera HTTPS al host oficial, con redirecciones deshabilitadas. Su conversión a texto es necesaria en memoria para HTTP; no se persiste y se liberan los recursos al terminar.

El script pagina ListModels, consulta los metadatos del modelo antiguo y realiza como máximo cuatro generaciones: generateContent y streamGenerateContent para cada candidato presente en el catálogo. No usa herramientas de pago, no hace reintentos y corta ante 401, 403 o 429. Usa un prompt sintético sin información del proyecto. Comprueba texto y un marcador exacto. La respuesta SSE se recibe y analiza completa: esta prueba valida el protocolo, no la latencia de entrega incremental del navegador.

Solo guarda evidencia sanitizada en `.p0-verification/gemini-live/report.json`, excluido de Git. No guarda respuestas crudas, cabeceras, clave ni mensajes de excepción. El informe no constituye aceptación de producción.

## Verificaciones ejecutadas

| Verificación | Resultado real |
| --- | --- |
| Parser PowerShell 5.1 del script | Sin errores sintácticos |
| Exclusión Git del informe local | Confirmada mediante `git check-ignore` |
| `git diff --check` | Sin errores en los cambios rastreados; archivos nuevos aún sin stage |
| Maven `-Dtest=AiModuleTests test -q` | 6 pruebas, 0 fallos, 0 errores, 0 omitidas; salida 0 |
| ListModels y generaciones con clave del usuario | Pendientes de entrada segura en su terminal |
| Regresión completa e integración | Pendientes de la corrección basada en evidencia |
| Variables efectivas de Render | No verificadas; no hay acceso autenticado disponible en esta sesión |
| Respuesta real desde Agile Velocity publicado | Pendiente; NO GO |

## Puertas pendientes

1. Leer el informe real sanitizado; distinguir falta de modelo, permisos, cuota y respuesta vacía.
2. Confirmar endpoint/modelos efectivos de Render y seleccionar solo candidatos que respondan correctamente.
3. Corregir adaptador y enrutamiento conservando la política local de Ollama, historial, memoria, adjuntos y confirmación de herramientas.
4. Ejecutar pruebas de contrato/regresión e integración aisladas. Las respuestas controladas de tests nunca se presentarán como éxito real de Gemini.
5. Promover feature → dev → qa → main y hacer push solo después de superar las puertas; revisar las diferencias de cada rama antes de fusionar.
6. Verificar el commit desplegado y una respuesta real en producción, todos los modos, SSE incremental, historial, memoria, documentos y acciones del agente sin operaciones destructivas. Solo entonces evaluar GO.
