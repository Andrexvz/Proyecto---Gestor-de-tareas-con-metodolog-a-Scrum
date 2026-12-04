package com.sena.scrum;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sena.scrum.ai.config.AiProperties;
import com.sena.scrum.ai.config.GeminiProductionConfiguration;
import com.sena.scrum.ai.model.AiMode;
import com.sena.scrum.ai.provider.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.assertj.core.api.Assertions.assertThat;

/** Local HTTP contract tests; these do not prove live Google or Render acceptance. */
class GeminiRecoveryTests {
    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicInteger calls = new AtomicInteger();
    private HttpServer server;
    private AiProperties properties;
    private GeminiProviderAdapter adapter;
    private int status;
    private String response;
    private String path;
    private String requestBody;

    @BeforeEach
    void setUp() throws Exception {
        status = 200;
        response = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"OK\"}]}}]}";
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            path = exchange.getRequestURI().toString();
            requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (var output = exchange.getResponseBody()) { output.write(bytes); }
            exchange.close();
        });
        server.start();
        properties = new AiProperties();
        properties.setProvider("gemini");
        properties.setGeminiApiKey("local-contract-fixture");
        properties.setGeminiBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta");
        adapter = new GeminiProviderAdapter(properties, mapper);
    }

    @AfterEach
    void stopServer() { server.stop(0); }

    private AiModelRouter router() {
        return new AiModelRouter(properties, adapter, new OpenAiCompatibleProviderAdapter(properties, mapper));
    }

    private AiProviderRequest request() {
        return AiProviderRequest.builder().systemPrompt("System context")
                .messages(List.of(
                        new AiProviderRequest.AiMessage("user", "Previous question"),
                        new AiProviderRequest.AiMessage("assistant", "Previous answer"),
                        new AiProviderRequest.AiMessage("user", "Document context")))
                .temperature(0.3).maxTokens(750).jsonMode(true).build();
    }

    @Test
    void allModesUseValidatedModelAndOtherProvidersRemainAvailable() {
        for (AiMode mode : AiMode.values()) {
            assertEquals("gemini-3.5-flash-lite", router().resolveModelForRequest(mode, mode));
        }
        properties.setProvider("groq");
        assertEquals(properties.getGroqModelFast(), router().resolveModelForRequest(AiMode.FAST, AiMode.FAST));
        properties.setProvider("ollama");
        assertEquals("qwen2.5:3b", router().resolveModelForRequest(AiMode.AUTO, AiMode.DEEP));
        assertEquals("qwen3:4b", router().resolveModelForRequest(AiMode.DEEP, AiMode.DEEP));
    }

    @Test
    void generatePreservesHistoryContextAndAgentJsonFormat() throws Exception {
        assertEquals("OK", adapter.generate(request()).getContent());
        assertEquals("/v1beta/models/gemini-3.5-flash-lite:generateContent", path);
        var payload = mapper.readTree(requestBody);
        assertEquals("System context", payload.at("/systemInstruction/parts/0/text").asText());
        assertEquals("model", payload.at("/contents/1/role").asText());
        assertEquals("Previous answer", payload.at("/contents/1/parts/0/text").asText());
        assertEquals("Document context", payload.at("/contents/2/parts/0/text").asText());
        assertEquals("application/json", payload.at("/generationConfig/responseMimeType").asText());
    }

    @Test
    void streamUsesSseEndpointAndOnlyVisibleText() throws Exception {
        response = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"hidden\",\"thought\":true},{\"text\":\"OK\"}]}}]}\n\n";
        var output = new StringBuilder();
        var completed = new AtomicBoolean();
        adapter.streamGenerate(request(), output::append, () -> completed.set(true));
        assertEquals("/v1beta/models/gemini-3.5-flash-lite:streamGenerateContent?alt=sse", path);
        assertEquals("OK", output.toString());
        assertTrue(completed.get());
    }

    @Test
    void emptyGenerationAndStreamCannotReportSuccess() {
        response = "{}";
        assertEquals("AI_EMPTY_RESPONSE", assertThrows(AiProviderException.class,
                () -> adapter.generate(request())).getCode());
        response = "data: {}\n\n";
        var completed = new AtomicBoolean();
        assertEquals("AI_EMPTY_RESPONSE", assertThrows(AiProviderException.class,
                () -> adapter.streamGenerate(request(), delta -> {}, () -> completed.set(true))).getCode());
        assertFalse(completed.get());
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 404, 429})
    void permanentErrorsAreNotRetriedOrLeaked(int errorStatus) {
        status = errorStatus;
        response = "private upstream diagnostic";
        var error = assertThrows(AiProviderException.class, () -> router().executeWithRetry(request(), AiMode.FAST));
        assertEquals(1, calls.get());
        assertFalse(error.getMessage().contains(response));
    }

    @Test
    void cancelledStreamDoesNotComplete() throws Exception {
        response = "data: {}\n\n";
        var completed = new AtomicBoolean();
        adapter.streamGenerate(request(), delta -> fail("Cancelled"), () -> completed.set(true), () -> true);
        assertFalse(completed.get());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AiProperties.class)
    @Import(GeminiProductionConfiguration.class)
    static class ProductionTestConfiguration {}

    private ApplicationContextRunner productionContext() {
        return new ApplicationContextRunner().withUserConfiguration(ProductionTestConfiguration.class)
                .withPropertyValues("spring.profiles.active=prod", "agile.ai.provider=gemini");
    }

    @Test
    void productionAcceptsValidatedDefaults() {
        productionContext().run(context -> assertThat(context).hasNotFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"gemini-model-fast", "gemini-model-deep", "gemini-base-url"})
    void productionRejectsBoundOverridesWithoutPrintingValues(String property) {
        productionContext().withPropertyValues("agile.ai." + property + "=invalid-override")
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable failure = context.getStartupFailure();
                    while (failure.getCause() != null) failure = failure.getCause();
                    assertFalse(failure.getMessage().contains("invalid-override"));
                    assertTrue(failure.getMessage().contains("verified model/endpoint"));
                });
    }
}
