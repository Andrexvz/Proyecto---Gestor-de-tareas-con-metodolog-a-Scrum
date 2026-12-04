# Informe de Preparación para Producción — Sprint 4 (P4 Bloque 1)

Fecha: 2026-12-04  
Rama: `feature/sprint-4-production-readiness` (base `05b6b98`, respaldo `backup/sprint-4-p3-before-p4` intacto).

---

## 1. Limpieza técnica y estado del repositorio

- **Compilación Java (`javac -Xlint` / `mvnw package`)**: `130` archivos principales y `12` de pruebas compilados sin advertencias ni errores.
- **Control de versiones y `.gitignore`**:
  - El repositorio partió limpio desde `05b6b98` con únicamente `test-results/` sin rastrear (artefactos temporales de Playwright).
  - Se añadió `test-results/` a `.gitignore`, conservando `.p0-verification/` ignorado y sin eliminar evidencias ni datos.
  - Verificado ausencia de secretos o archivos `.env` reales preparados para subir a GitHub (`!.env.example` únicamente).

---

## 2. Seguridad de producción y variables de entorno obligatorias

- **`backend/src/main/resources/application-prod.yml`**: externaliza `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `CORS_ALLOWED_ORIGINS`, `PASSWORD_RESET_URL`; desactiva `spring.jpa.show-sql`, `springdoc.api-docs.enabled=false` y `springdoc.swagger-ui.enabled=false`.
- **Variables obligatorias para `prod`**:
  - `SPRING_PROFILES_ACTIVE=prod`
  - `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
  - `JWT_SECRET` (mínimo 32 bytes aleatorios en Base64/hex)
  - `CORS_ALLOWED_ORIGINS` (orígenes explícitos; `*` rechazado)
  - Gateway: `USE_LOCAL_STORE=false`, `SPRING_BACKEND_URL=http://127.0.0.1:8080`, `PORT=3000`
  - SMTP (pendiente de proveedor real): `PASSWORD_RESET_ENABLED=true`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `PASSWORD_RESET_URL`
  - IA (local por ahora): `AI_PROVIDER=ollama`, `OLLAMA_ENABLED=false` (en servidor sin Ollama) o `true` (en entorno local con Ollama).

---

## 3. Aceptación del perfil `prod` (sobre PostgreSQL 15 aislado `scrum_block4_isolated_20261203`)

| Verificación | Resultado |
| :--- | :--- |
| Arranque con configuración incompleta/insegura (`CORS_ALLOWED_ORIGINS=*`, sin BD activa) | **Rechazado** (`EXIT_CODE=1`, no arranca) |
| Arranque `--spring.profiles.active=prod` + Liquibase + `scrum_block4_isolated_20261203` | **PASS** |
| `GET /actuator/health` | **200** (`{"status":"UP"}`) |
| `GET /v3/api-docs` y `GET /actuator/env` en `prod` | **Bloqueados** (`401`/`403`/`404`) |
| CORS (`http://localhost:3000` vs `https://evil.example`) | **PASS** (permite origen confiable, omite no confiable) |
| Gateway `--prod` (`USE_LOCAL_STORE=false`) + Login + `GET /api/v1/projects` sin Ollama | **200 PASS** (MVP operativo sin IA y sin fallback JSON) |
| `POST /api/v1/ai/chat` con `OLLAMA_ENABLED=false` | **503** controlado |

---

## 4. Procedimiento de rotación de secretos históricos/demo

1. Generar nuevo `JWT_SECRET` (`openssl rand -base64 48` o equivalente CSPRNG) y actualizar la variable de entorno del backend.
2. Rotar la contraseña de PostgreSQL dentro de la instancia (`ALTER USER <usuario> WITH PASSWORD '<nueva>';`) y actualizar `DB_PASSWORD` en el gestor de secretos del servidor.
3. Rotar contraseñas de usuarios seed/demo (`admin@velocity.dev`, `po@velocity.dev`, `sm@velocity.dev`, `dev1@velocity.dev`) antes de exponer cualquier entorno compartido.
4. Revocar y regenerar cualquier API key histórica si se habilita IA en la nube.

---

## 5. Opciones para alojar IA externamente (solo documentación, sin contratar ni implementar)

1. **Ollama en VPS / VM con GPU o CPU dedicada**: mantiene compatibilidad 100 % con el adaptador actual (`OLLAMA_BASE_URL=https://<host-privado>/v1`) sin depender del portátil.
2. **Proveedor OpenAI-compatible administrado (Groq / OpenAI / Gemini)**: soportado por `AiModelRouter` cambiando únicamente `AI_PROVIDER` y la API key en variables de entorno del backend.

---

## 6. Bloqueos reales pendientes para producción pública

1. Validación formal contra el documento **SRS 2.0**.
2. Aceptación definitiva de **P0** sobre el alcance completo.
3. **Rotación real de secretos** y credenciales demo en el entorno destino.
4. Configuración y prueba de entrega real con **SMTP**.
5. Decisión e implementación de **IA remota** (para no depender del portátil).
6. **Evaluación humana SUS** con 5 participantes reales y cierre de hallazgos residuales de accesibilidad de P2.
