package com.sena.scrum.security;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import java.net.URI;
import java.nio.charset.StandardCharsets;

@Component
@ConditionalOnProperty(name = "app.password-reset.provider", havingValue = "smtp", matchIfMissing = true)
@RequiredArgsConstructor
public class SmtpPasswordResetDelivery implements PasswordResetDelivery {
    private final ObjectProvider<JavaMailSender> mailSender;
    @Value("${app.password-reset.enabled:false}") private boolean enabled;
    @Value("${app.password-reset.from:}") private String from;
    @Value("${app.password-reset.reset-url:}") private String resetUrl;
    @Value("${spring.mail.username:}") private String username;
    @Value("${spring.mail.password:}") private String password;

    @PostConstruct
    void validateConfiguration() {
        if (!enabled) return;
        if (mailSender.getIfAvailable() == null || from.isBlank() || username.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Password recovery requires SMTP credentials and a sender address");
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

    public boolean isAvailable() { return enabled; }

    // Synchronous inside the worker transaction: SMTP failure rolls back token issuance.
    public void send(String email, String token) {
        if (!enabled) throw new IllegalStateException("Password recovery delivery is disabled");
        try {
            String link = resetUrl + "#reset-token=" + token;
            String safeLink = HtmlUtils.htmlEscape(link);
            var message = mailSender.getObject().createMimeMessage();
            var helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from, "Agile Velocity");
            helper.setTo(email);
            helper.setSubject("Restablece tu contraseña · Agile Velocity");
            helper.setText("Agile Velocity\n\nRestablece tu contraseña: " + link
                    + "\n\nEl enlace vence en 15 minutos y solo puede usarse una vez."
                    + "\nSi no solicitaste este cambio, ignora este mensaje. Tu contraseña no cambiará.",
                    """
                    <!doctype html><html lang="es"><body style="margin:0;background:#f3f4f8;font-family:Arial,sans-serif;color:#202036">
                    <table role="presentation" width="100%%" cellpadding="0" cellspacing="0"><tr><td align="center" style="padding:32px 16px">
                    <table role="presentation" width="100%%" style="max-width:560px;background:#ffffff;border-radius:16px" cellpadding="28">
                    <tr><td style="background:#161625;color:#ffffff;border-radius:16px 16px 0 0;font-size:24px;font-weight:bold">Agile Velocity</td></tr>
                    <tr><td><h1 style="font-size:24px">Restablece tu contraseña</h1>
                    <p style="line-height:1.6">Recibimos una solicitud para recuperar el acceso a tu cuenta.</p>
                    <p style="padding:16px 0"><a href="%s" style="display:inline-block;background:#6d28d9;color:#ffffff;padding:16px 24px;border-radius:8px;text-decoration:none;font-weight:bold">Restablecer contraseña</a></p>
                    <p style="line-height:1.6">Este enlace vence en <strong>15 minutos</strong> y solo puede usarse una vez.</p>
                    <p style="line-height:1.6">Si no solicitaste este cambio, ignora este correo. Tu contraseña seguirá siendo la misma.</p>
                    <hr style="border:0;border-top:1px solid #e5e7eb"><p style="font-size:12px;line-height:1.6">Si el botón no funciona, copia este enlace en tu navegador:<br><a href="%s" style="color:#6d28d9;word-break:break-all">%s</a></p>
                    </td></tr></table></td></tr></table></body></html>
                    """.formatted(safeLink, safeLink, safeLink));
            mailSender.getObject().send(message);
        } catch (Exception ex) {
            // Do not retain SMTP causes: they may contain credentials, recipients or message content.
            throw new IllegalStateException("Password recovery SMTP delivery failed");
        }
    }
}