package com.sena.scrum.service;

import com.sena.scrum.model.dto.ForgotPasswordRequest;
import com.sena.scrum.security.PasswordResetDelivery;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Service
@Slf4j
public class PasswordRecoveryRequests {
    private final AuthService auth;
    private final PasswordResetDelivery delivery;
    private final Executor executor;
    private final MeterRegistry metrics;
    private final Map<String, Bucket> limits = new HashMap<>();
    private final Clock clock = Clock.systemUTC();
    private volatile long unavailableUntil;
    private record Bucket(int count, long expires) {}

    public PasswordRecoveryRequests(AuthService auth, PasswordResetDelivery delivery,
            @Qualifier("passwordResetExecutor") Executor executor, MeterRegistry metrics) {
        this.auth = auth;
        this.delivery = delivery;
        this.executor = executor;
        this.metrics = metrics;
    }

    // Bounded in-memory limits per instance. Never trust client-supplied forwarding headers.
    private synchronized void limit(String key, int maximum) {
        long now = clock.millis();
        limits.entrySet().removeIf(entry -> entry.getValue().expires() <= now);
        Bucket bucket = limits.get(key);
        if (bucket == null) {
            if (limits.size() >= 10000) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
            bucket = new Bucket(0, now + 15 * 60_000);
        }
        if (bucket.count() >= maximum) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Demasiadas solicitudes. Intenta de nuevo en 15 minutos.");
        limits.put(key, new Bucket(bucket.count() + 1, bucket.expires()));
    }

    public void limitReset(String peer) { limit("reset:" + peer, 30); }

    public Map<String, String> submit(ForgotPasswordRequest request, String peer) {
        limit("ip:" + peer, 20);
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        limit("email:" + AuthService.hashToken(email), 5);
        if (!delivery.isAvailable() || clock.millis() < unavailableUntil) throw unavailable();
        try {
            // Queue both known and unknown addresses before any account lookup.
            executor.execute(() -> {
                try {
                    auth.forgotPassword(new ForgotPasswordRequest(email));
                    metrics.counter("password.recovery.processed").increment();
                } catch (Exception ex) {
                    unavailableUntil = clock.millis() + 60_000;
                    metrics.counter("password.recovery.failed").increment();
                    log.warn("Password recovery processing failed; check SMTP and database availability");
                }
            });
        } catch (RejectedExecutionException ex) {
            throw unavailable();
        }
        return Map.of("message", "Solicitud aceptada para procesamiento. Si el correo está registrado, se intentará enviar un enlace válido por 15 minutos. Si no llega, reintenta más tarde.");
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Recuperación temporalmente no disponible");
    }
}