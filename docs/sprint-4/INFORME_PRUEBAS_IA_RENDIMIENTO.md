# Informe de Pruebas de Inteligencia Artificial, Rendimiento y Estabilidad — Sprint 4 (P3 Bloque 3)

Fecha: 2026-12-03  
Rama: `feature/sprint-4-integral-testing`  
Entorno aislado: `scrum_block4_isolated_20261203` (`PostgreSQL 15`, `:55434`, `USE_LOCAL_STORE=false`, `scrum_task_db` detenido e intacto) + Ollama `0.40.19` en `127.0.0.1:11434`.

---

## 1. Decisión de proveedor y causa raíz del error `503 !== 200`

- **Proveedor principal conservado**: **Ollama** (`qwen2.5:3b` para `FAST`/`TUTOR`/`AGENT`/`AUTO` rápido; `qwen3:4b` para `DEEP`). No se migró a Gemini, Groq ni OpenAI API; la decisión sobre IA en la nube queda diferida para P4.
- **Causa raíz de `503 !== 200` en `test/ai-copilot-integration.test.ts` (prueba 7)**:
  - En P3 Bloque 2, `ollama serve` estaba apagado (`Ollama initially running: False`), mientras `OpenAiCompatibleProviderAdapter.isConfigured()` reportaba `configured: true` cuando `agile.ai.ollama-enabled=true` sin verificar conectividad TCP en `127.0.0.1:11434`.
  - Al iniciar `ollama serve` y configurar `AI_PROVIDER=ollama` y `OLLAMA_ENABLED=true` con los modelos existentes (`qwen2.5:3b` `1.8 GB` y `qwen3:4b` `2.33 GB`), la prueba 7 pasó **sin modificar ninguna aserción** (`7/7 PASS`, prueba 7 en `38.01 s`).
- **Corrección de autorización en `AiController.java` (línea 276)**:
  - `POST /api/v1/ai/assist/tasks` tenía `@PreAuthorize("hasAnyRole('ADMINISTRADOR', 'PRODUCT_OWNER', 'SCRUM_MASTER', 'DEVELOPER')")`, rechazando con `403` a usuarios con rol global `ROLE_USER` que poseen rol `SCRUM_MASTER`/`PRODUCT_OWNER`/`DEVELOPER` en `project_memberships`.
  - Se alineó con `/api/v1/ai/generate-story` usando `@PreAuthorize("isAuthenticated()")`, conservando la autorización real por proyecto en `AiCopilotService.assistTasks()` (`requireActor`, `requireRead(projectId)`, `requireSameProject`).

---

## 2. Rendimiento medido de Ollama (`Intel Core i5-13420H · 24 GB DDR5 · Intel UHD · Windows 11`)

Medición controlada vía `http://127.0.0.1:11434/api/generate` (`stream=true`, `num_predict=80`), descargando modelos (`keep_alive=0`) antes del arranque en frío:

| Modelo | Estado | TTFT (primer token) | Tiempo total | Tokens | Velocidad | RAM proceso servidor (`ollama*`) | CPU sistema |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `qwen2.5:3b` (`1.8 GB`) | **COLD** | `2077 ms` | `3582 ms` | `29` | `19.02 tok/s` | `40.7 MB` | `14 %` |
| `qwen2.5:3b` (`1.8 GB`) | **WARM** | `60 ms` | `2134 ms` | `41` | `19.78 tok/s` | `40.8 MB` | `33 %` |
| `qwen3:4b` (`2.33 GB`) | **COLD** | `4138 ms` | `9868 ms` | `80` | `13.96 tok/s` | `41.2 MB` | `25 %` |
| `qwen3:4b` (`2.33 GB`) | **WARM** | `81 ms` | `5694 ms` | `80` | `14.26 tok/s` | `41.2 MB` | `15 %` |

*Nota*: `OllamaRAM` corresponde al `WorkingSet64` del proceso servidor Go; los tensores del modelo residen en el runner/aceleración Vulkan de sistema. No se modificaron parámetros permanentes de Ollama.

---

## 3. Resultados funcionales, estabilidad y resiliencia

| Verificación | Alcance | Resultado | Evidencia |
| :--- | :--- | :--- | :--- |
| `test/ai-copilot-integration.test.ts` | Seguridad 401, `/status`, `/proactive`, aislamiento historial, `.exe`/confirmaciones, `SafeMarkdown`, proveedor real Ollama (chat, SSE, `generate-story`) | **7/7 PASS** (`39.56 s`) | Corrida Node `tsx` contra `:3000`/`:8080` + Ollama |
| `e2e-playwright/p3-ai-e2e.spec.ts` (`msedge`, `dist/`) | **AI-01**: copiloto global, modos, adjunto `.txt`, respuesta real Ollama `qwen2.5:3b` (`11.0s`). **AI-02**: concurrencia mismo usuario (`[200, 429]`), enrutamiento `FAST` -> `qwen2.5:3b`, `/assist/tasks` (`200`), cancelación SSE `AbortController` | **2/2 PASS** (`1.0 m`) | `.p0-verification/p3-block3-screenshots/01-ai-copilot-chat.png` |
| Resiliencia con Ollama detenido | `ollama serve` detenido; `GET /api/v1/projects` sigue `200`; `POST /api/v1/ai/chat` responde `503` (`AI_PROVIDER_ERROR`); UI muestra mensaje de error sin bloquear ni colgarse | **PASS** | `.p0-verification/p3-block3-screenshots/02-ai-ollama-down-503.png` |
| `P3AiStabilityPostgresTests` (Java + PostgreSQL 15) | `401` anónimo, `503` con Ollama apagado, `400` prompt vacío, persistencia e historial en PostgreSQL, aislamiento cruzado (`404`), memoria/proactive, `.txt`/`.csv` válidos, rechazo `.exe`/`.docx` corrupto, confirmaciones/cancelación y límite `429` | **PASS** (integrado en suite `70/70`) | `backend/src/test/java/com/sena/scrum/P3AiStabilityPostgresTests.java` |

---

## 4. Cobertura JaCoCo 0.8.12 (comparativa P3 Bloque 1 vs P3 Bloque 3)

Filtro comparable (`P3AiStabilityPostgresTests` + las 10 suites previas = **70 pruebas**, `185` clases analizadas):

| Métrica | P3 Bloque 1 (`69` pruebas) | P3 Bloque 3 (`70` pruebas) | Variación |
| :--- | :---: | :---: | :---: |
| **Líneas globales** | `47.62 %` (`2135/4483`) | **55.88 %** (`2505/4483`) | **+8.26 pp** |
| **Ramas globales** | `24.74 %` (`704/2846`) | **29.09 %** (`828/2846`) | **+4.35 pp** |
| **Instrucciones globales** | `42.75 %` | **48.55 %** (`16347/33670`) | **+5.80 pp** |
| `com.sena.scrum.ai.controller` (líneas) | `0.83 %` | **38.33 %** (`46/120`) | **+37.50 pp** |
| `com.sena.scrum.ai.service` (líneas) | `11.63 %` | **32.46 %** (`469/1445`) | **+20.83 pp** |
| `com.sena.scrum.service` (líneas) | `81.30 %` | **81.30 %** (`1039/1278`) | Estable |
| `com.sena.scrum.security` (líneas) | `77.78 %` | **77.78 %** (`63/81`) | Estable |

---

## 5. Cierre de entorno y pendientes conservados

- Todos los servicios temporales (`Spring Boot`, `Gateway`, `ollama serve` y `scrum_block4_isolated_20261203`) fueron detenidos al cierre; `docker ps` y `Get-Process ollama*` vacíos.
- Pendientes conservados: validación formal **SRS 2.0**, aceptación definitiva de **P0**, rotación real de secretos/demo, **SMTP real**, decisión sobre **IA en la nube para P4**, aceptación del perfil `prod`, evaluación humana SUS con 5 participantes reales (P2) y hallazgos residuales de accesibilidad de P2.
