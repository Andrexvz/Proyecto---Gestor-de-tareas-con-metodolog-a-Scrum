package com.sena.scrum.security;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class SmtpPasswordResetDelivery implements PasswordResetDelivery {
    private final ObjectProvider<JavaMailSender> mailSender;
    private final ApplicationEventPublisher events;
    @Value("${app.password-reset.enabled:false}") private boolean enabled;
    @Value("${app.password-reset.from:}") private String from;

    @PostConstruct
    void validateConfiguration() {
        if (enabled && (mailSender.getIfAvailable() == null || from.isBlank())) {
            throw new IllegalStateException("Password recovery requires SMTP and a sender address");
        }
    }

    public boolean isAvailable() { return enabled; }

    public void send(String email, String token) {
        if (!enabled) throw new IllegalStateException("Password recovery delivery is disabled");
        events.publishEvent(new DeliveryRequest(email, token));
    }

    @Async("passwordResetExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void deliver(DeliveryRequest request) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(request.email());
            message.setSubject("Agile Velocity: recuperación de contraseña");
            message.setText("Usa este token en Recuperar contraseña de Agile Velocity dentro de 15 minutos:\n\n"
                    + request.token() + "\n\nSi no solicitaste el cambio, ignora este mensaje.");
            mailSender.getObject().send(message);
        } catch (Exception ex) {
            // SMTP exceptions may contain addresses, credentials or message contents.
            log.warn("Password recovery email delivery failed; verify the SMTP configuration");
        }
    }

    public record DeliveryRequest(String email, String token) { }
}
