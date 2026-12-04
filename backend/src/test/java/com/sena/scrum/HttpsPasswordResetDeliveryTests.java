package com.sena.scrum;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sena.scrum.security.HttpsPasswordResetDelivery;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class HttpsPasswordResetDeliveryTests {

    @Test
    void disabledDeliverySkipsValidationAndReportsUnavailable() {
        HttpsPasswordResetDelivery delivery = new HttpsPasswordResetDelivery(new ObjectMapper());
        ReflectionTestUtils.setField(delivery, "enabled", false);

        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(delivery, "validateConfiguration"));
        assertFalse(delivery.isAvailable());
        assertThrows(IllegalStateException.class, () -> delivery.send("user@example.com", "token-123"));
    }

    @Test
    void enabledDeliveryRequiresBrevoKeyFromAndHttpsLoginUrl() {
        HttpsPasswordResetDelivery delivery = new HttpsPasswordResetDelivery(new ObjectMapper());
        ReflectionTestUtils.setField(delivery, "enabled", true);
        ReflectionTestUtils.setField(delivery, "brevoApiKey", "");
        ReflectionTestUtils.setField(delivery, "from", "no-reply@example.com");
        ReflectionTestUtils.setField(delivery, "resetUrl", "https://app.example.com/login");

        assertThrows(IllegalStateException.class, () -> ReflectionTestUtils.invokeMethod(delivery, "validateConfiguration"));

        ReflectionTestUtils.setField(delivery, "brevoApiKey", "test-key-placeholder");
        ReflectionTestUtils.setField(delivery, "resetUrl", "http://app.example.com/login");
        assertThrows(IllegalStateException.class, () -> ReflectionTestUtils.invokeMethod(delivery, "validateConfiguration"));

        ReflectionTestUtils.setField(delivery, "resetUrl", "https://app.example.com/login");
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(delivery, "validateConfiguration"));
        assertTrue(delivery.isAvailable());
    }
}
