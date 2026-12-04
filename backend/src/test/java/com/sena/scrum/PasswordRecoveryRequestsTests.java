package com.sena.scrum;

import com.sena.scrum.model.dto.ForgotPasswordRequest;
import com.sena.scrum.security.PasswordResetDelivery;
import com.sena.scrum.service.AuthService;
import com.sena.scrum.service.PasswordRecoveryRequests;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.ArrayList;
import java.util.concurrent.RejectedExecutionException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordRecoveryRequestsTests {
    @Test void queuesBothAddressesBeforeLookupAndReturnsIdenticalAcceptance() {
        var auth = mock(AuthService.class);
        var delivery = mock(PasswordResetDelivery.class);
        when(delivery.isAvailable()).thenReturn(true);
        var jobs = new ArrayList<Runnable>();
        var service = new PasswordRecoveryRequests(auth, delivery, jobs::add, new SimpleMeterRegistry());
        assertEquals(service.submit(new ForgotPasswordRequest("known@example.test"), "peer"),
                service.submit(new ForgotPasswordRequest("unknown@example.test"), "peer"));
        verifyNoInteractions(auth);
        assertEquals(2, jobs.size());
        jobs.forEach(Runnable::run);
        verify(auth, times(2)).forgotPassword(any());
    }

    @Test void disabledAndSaturatedDeliveryReturn503WithoutLookup() {
        var auth = mock(AuthService.class);
        var delivery = mock(PasswordResetDelivery.class);
        var service = new PasswordRecoveryRequests(auth, delivery, job -> {
            throw new RejectedExecutionException("private details");
        }, new SimpleMeterRegistry());
        assertEquals(503, assertThrows(ResponseStatusException.class,
                () -> service.submit(new ForgotPasswordRequest("a@example.test"), "peer")).getStatusCode().value());
        when(delivery.isAvailable()).thenReturn(true);
        assertEquals(503, assertThrows(ResponseStatusException.class,
                () -> service.submit(new ForgotPasswordRequest("b@example.test"), "peer")).getStatusCode().value());
        verifyNoInteractions(auth);
    }

    @Test void smtpFailureIsCountedAndCircuitRejectsAllAddressesUniformly() {
        var auth = mock(AuthService.class);
        var delivery = mock(PasswordResetDelivery.class);
        when(delivery.isAvailable()).thenReturn(true);
        doThrow(new IllegalStateException("sensitive detail")).when(auth).forgotPassword(any());
        var metrics = new SimpleMeterRegistry();
        var service = new PasswordRecoveryRequests(auth, delivery, Runnable::run, metrics);
        service.submit(new ForgotPasswordRequest("a@example.test"), "peer");
        assertEquals(1, metrics.counter("password.recovery.failed").count());
        assertEquals(0, metrics.counter("password.recovery.processed").count());
        assertEquals(503, assertThrows(ResponseStatusException.class,
                () -> service.submit(new ForgotPasswordRequest("unknown@example.test"), "peer")).getStatusCode().value());
    }

    @Test void limitsNormalizedMailboxAcrossPeersAndPeerAcrossMailboxesAndResetAttempts() {
        var delivery = mock(PasswordResetDelivery.class);
        when(delivery.isAvailable()).thenReturn(true);
        var service = new PasswordRecoveryRequests(mock(AuthService.class), delivery, job -> {}, new SimpleMeterRegistry());
        for (int i = 0; i < 5; i++) service.submit(new ForgotPasswordRequest("A@example.test"), "peer" + i);
        assertEquals(429, assertThrows(ResponseStatusException.class,
                () -> service.submit(new ForgotPasswordRequest("a@EXAMPLE.test"), "other")).getStatusCode().value());
        for (int i = 0; i < 20; i++) service.submit(new ForgotPasswordRequest(i + "@example.test"), "shared");
        assertEquals(429, assertThrows(ResponseStatusException.class,
                () -> service.submit(new ForgotPasswordRequest("another@example.test"), "shared")).getStatusCode().value());
        for (int i = 0; i < 30; i++) service.limitReset("resetPeer");
        assertEquals(429, assertThrows(ResponseStatusException.class,
                () -> service.limitReset("resetPeer")).getStatusCode().value());
    }
}
