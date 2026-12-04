package com.sena.scrum.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * HTTPS-based password reset delivery using Brevo transactional email API.
 * Suitable for PaaS environments like Render Free where outbound SMTP is restricted.
 */
@Component
@ConditionalOnProperty(name = "app.password-reset.provider", havingValue = "brevo")
@RequiredArgsConstructor
public class HttpsPasswordResetDelivery implements PasswordResetDelivery {

    private static final URI BREVO_ENDPOINT = URI.create("https://api.brevo.com/v3/smtp/email");

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Value("${app.password-reset.enabled:false}")
    private boolean enabled;

    @Value("${app.password-reset.brevo-api-key:}")
    private String brevoApiKey;

    @Value("${app.password-reset.from:}")
    private String from;

    @Value("${app.password-reset.reset-url:}")
    private String resetUrl;

    @PostConstruct
    void validateConfiguration() {
        if (!enabled) return;
        if (brevoApiKey.isBlank() || from.isBlank()) {
            throw new IllegalStateException("Password recovery via Brevo requires BREVO_API_KEY and PASSWORD_RESET_FROM");
        }
        try {
            URI url = URI.create(resetUrl);
            if (!"https".equals(url.getScheme()) || url.getHost() == null || url.getUserInfo() != null
                    || url.getRawQuery() != null || url.getRawFragment() != null || !"/login".equals(url.getPath())) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Password recovery requires a trusted HTTPS URL ending in /login, without query or fragment");
        }
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }

    @Override
    public void send(String email, String token) {
        if (!enabled) {
            throw new IllegalStateException("Password recovery delivery is disabled");
        }
        String link = resetUrl + "?resetToken=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
        String safeLink = HtmlUtils.htmlEscape(link);
        String htmlContent = "<p>Recibimos una solicitud para restablecer tu contraseña en Agile Velocity.</p>"
                + "<p><a href=\"" + safeLink + "\">Restablecer contraseña</a></p>"
                + "<p>Este enlace expira en 30 minutos. Si no realizaste esta solicitud, ignora este mensaje.</p>";

        Map<String, Object> payload = Map.of(
                "sender", Map.of("email", from, "name", "Agile Velocity"),
                "to", List.of(Map.of("email", email)),
                "subject", "Recuperación de contraseña — Agile Velocity",
                "htmlContent", htmlContent
        );

        try {
            String body = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder(BREVO_ENDPOINT)
                    .timeout(Duration.ofSeconds(10))
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .header("api-key", brevoApiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Brevo HTTPS delivery failed with status " + response.statusCode());
            }
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Failed to send password reset email via HTTPS", ex);
        }
    }
}
