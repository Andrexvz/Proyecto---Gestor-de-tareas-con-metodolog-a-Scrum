package com.sena.scrum.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sena.scrum.ai.config.AiProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

@Slf4j
@Component
@RequiredArgsConstructor
public class GeminiProviderAdapter implements AiProviderAdapter {

    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Override
    public String getProviderName() {
        return "gemini";
    }

    @Override
    public boolean isConfigured() {
        String key = properties.getGeminiApiKey();
        return key != null && !key.isBlank() && !key.contains("MY_GEMINI_API_KEY");
    }

    @Override
    public String resolveModel(boolean deepReasoning) {
        return deepReasoning ? properties.getGeminiModelDeep() : properties.getGeminiModelFast();
    }

    @Override
    public AiProviderResponse generate(AiProviderRequest request) throws AiProviderException {
        ensureConfigured();
        String model = request.getModel() != null ? request.getModel() : resolveModel(false);
        String url = String.format("%s/models/%s:generateContent",
                properties.getGeminiBaseUrl(), model);

        long start = System.currentTimeMillis();
        try {
            String bodyJson = objectMapper.writeValueAsString(buildPayload(request));
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(properties.getTimeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", properties.getGeminiApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(bodyJson, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            handleErrorStatus(response.statusCode(), response.body());

            JsonNode root = objectMapper.readTree(response.body());
            String text = extractTextFromCandidate(root);
            requireVisibleText(!text.isBlank());
            JsonNode usage = root.path("usageMetadata");
            int promptTokens = usage.path("promptTokenCount").asInt(0);
            int completionTokens = usage.path("candidatesTokenCount").asInt(0);

            return AiProviderResponse.builder()
                    .content(text)
                    .provider(getProviderName())
                    .model(model)
                    .promptTokens(promptTokens)
                    .completionTokens(completionTokens)
                    .totalTokens(promptTokens + completionTokens)
                    .latencyMs(System.currentTimeMillis() - start)
                    .build();
        } catch (AiProviderException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[GeminiAdapter] Request failed: {}", e.getClass().getSimpleName());
            throw new AiProviderException("Error al comunicarse con Google Gemini.", 503, "AI_PROVIDER_ERROR", e);
        }
    }

    @Override
    public void streamGenerate(AiProviderRequest request, Consumer<String> onDelta, Runnable onComplete) throws AiProviderException {
        streamGenerate(request, onDelta, onComplete, () -> false, null);
    }

    @Override
    public void streamGenerate(
            AiProviderRequest request,
            Consumer<String> onDelta,
            Runnable onComplete,
            BooleanSupplier isCancelled
    ) throws AiProviderException {
        streamGenerate(request, onDelta, onComplete, isCancelled, null);
    }

    @Override
    public void streamGenerate(
            AiProviderRequest request,
            Consumer<String> onDelta,
            Runnable onComplete,
            BooleanSupplier isCancelled,
            Consumer<StreamMetrics> onMetrics
    ) throws AiProviderException {
        ensureConfigured();
        String model = request.getModel() != null ? request.getModel() : resolveModel(false);
        String url = String.format("%s/models/%s:streamGenerateContent?alt=sse",
                properties.getGeminiBaseUrl(), model);
        int timeoutSec = (request.getMaxTokens() > 0 && request.getMaxTokens() <= 900)
                ? Math.max(15, properties.getFastTimeoutSeconds())
                : Math.max(30, properties.getTimeoutSeconds());

        try {
            String bodyJson = objectMapper.writeValueAsString(buildPayload(request));
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(timeoutSec))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", properties.getGeminiApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(bodyJson, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<java.io.InputStream> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                try (var errorStream = response.body()) {
                    handleErrorStatus(response.statusCode(), "");
                }
            }

            boolean receivedText = false;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (Thread.currentThread().isInterrupted() || (isCancelled != null && isCancelled.getAsBoolean())) {
                        log.debug("[GeminiAdapter] Stream cancelled by client");
                        return;
                    }
                    if (line.startsWith("data:")) {
                        String json = line.substring(5).trim();
                        if (json.isEmpty() || "[DONE]".equals(json)) continue;
                        JsonNode root = objectMapper.readTree(json);
                        String delta = extractTextFromCandidate(root);
                        if (!delta.isEmpty()) {
                            receivedText |= !delta.isBlank();
                            onDelta.accept(delta);
                        }
                    }
                }
            }
            if (isCancelled == null || !isCancelled.getAsBoolean()) {
                requireVisibleText(receivedText);
                onComplete.run();
            }
        } catch (AiProviderException e) {
            throw e;
        } catch (Exception e) {
            if (isCancelled != null && isCancelled.getAsBoolean()) {
                log.debug("[GeminiAdapter] Stream aborted cleanly");
                return;
            }
            log.warn("[GeminiAdapter] Stream failed: {}", e.getClass().getSimpleName());
            throw new AiProviderException("Error de streaming con Google Gemini.", 503, "AI_STREAM_ERROR", e);
        }
    }

    private void ensureConfigured() throws AiProviderException {
        if (!isConfigured()) {
            throw new AiProviderException(
                    "El proveedor Google Gemini no tiene configurada la variable GEMINI_API_KEY.",
                    503,
                    "AI_PROVIDER_NOT_CONFIGURED"
            );
        }
    }

    private Map<String, Object> buildPayload(AiProviderRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (request.getSystemPrompt() != null && !request.getSystemPrompt().isBlank()) {
            payload.put("systemInstruction", Map.of(
                    "parts", List.of(Map.of("text", request.getSystemPrompt()))
            ));
        }

        List<Map<String, Object>> contents = new ArrayList<>();
        if (request.getMessages() != null) {
            for (AiProviderRequest.AiMessage msg : request.getMessages()) {
                String role = "assistant".equalsIgnoreCase(msg.getRole()) ? "model" : "user";
                contents.add(Map.of(
                        "role", role,
                        "parts", List.of(Map.of("text", msg.getContent() != null ? msg.getContent() : ""))
                ));
            }
        }
        payload.put("contents", contents);

        Map<String, Object> genConfig = new LinkedHashMap<>();
        genConfig.put("temperature", request.getTemperature() > 0 ? request.getTemperature() : 0.4);
        if (request.getMaxTokens() > 0) {
            genConfig.put("maxOutputTokens", request.getMaxTokens());
        }
        if (request.isJsonMode()) {
            genConfig.put("responseMimeType", "application/json");
        }
        payload.put("generationConfig", genConfig);
        return payload;
    }

    private String extractTextFromCandidate(JsonNode root) {
        JsonNode parts = root.path("candidates").path(0).path("content").path("parts");
        if (parts.isArray() && !parts.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode part : parts) {
                if (part.has("text") && !part.path("thought").asBoolean(false)) {
                    sb.append(part.get("text").asText(""));
                }
            }
            return sb.toString();
        }
        return "";
    }

    private void requireVisibleText(boolean receivedText) throws AiProviderException {
        if (!receivedText) {
            throw new AiProviderException("Google Gemini no devolvio texto util. Intenta nuevamente.",
                    502, "AI_EMPTY_RESPONSE");
        }
    }

    private void handleErrorStatus(int status, String body) throws AiProviderException {
        if (status >= 200 && status < 300) return;
        log.warn("[GeminiAdapter] HTTP {} from provider", status);
        if (status == 400) {
            throw new AiProviderException("Solicitud inválida enviada a Google Gemini (400).", 400, "AI_BAD_REQUEST");
        }
        if (status == 401 || status == 403) {
            throw new AiProviderException("Credenciales inválidas o sin permiso para Google Gemini.", 502, "AI_AUTH_ERROR");
        }
        if (status == 404) {
            throw new AiProviderException("Modelo o endpoint no disponible en Google Gemini (404).", 502, "AI_MODEL_NOT_FOUND");
        }
        if (status == 429) {
            throw new AiProviderException("Cuota o límite de tasa excedido en Google Gemini (429).", 429, "AI_RATE_LIMIT");
        }
        if (status == 503) {
            throw new AiProviderException("Google Gemini está temporalmente sobrecargado (503). Intenta nuevamente.", 503, "AI_PROVIDER_UNAVAILABLE");
        }
        throw new AiProviderException("El proveedor de IA respondió con error HTTP " + status, 503, "AI_PROVIDER_UNAVAILABLE");
    }
}
