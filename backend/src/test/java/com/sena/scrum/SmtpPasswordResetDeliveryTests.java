package com.sena.scrum;

import com.sena.scrum.security.SmtpPasswordResetDelivery;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmtpPasswordResetDeliveryTests {
    @SuppressWarnings("unchecked")
    private SmtpPasswordResetDelivery configured(JavaMailSender sender) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        when(provider.getObject()).thenReturn(sender);
        var delivery = new SmtpPasswordResetDelivery(provider);
        ReflectionTestUtils.setField(delivery, "enabled", true);
        ReflectionTestUtils.setField(delivery, "from", "sender@example.test");
        ReflectionTestUtils.setField(delivery, "username", "sender@example.test");
        ReflectionTestUtils.setField(delivery, "password", "test-only");
        ReflectionTestUtils.setField(delivery, "resetUrl", "https://trusted.example.test/login");
        return delivery;
    }

    @Test void rejectsUnsafeUrlsAndMissingCredentialsBeforeStarting() {
        var delivery = configured(mock(JavaMailSender.class));
        for (String url : new String[] {"http://trusted.example.test/login", "https://evil.test@trusted.example.test/login",
                "https://trusted.example.test/login?next=evil", "https://trusted.example.test/login#fragment",
                "//trusted.example.test/login", "https://trusted.example.test/other"}) {
            ReflectionTestUtils.setField(delivery, "resetUrl", url);
            assertThrows(IllegalStateException.class, () -> ReflectionTestUtils.invokeMethod(delivery, "validateConfiguration"));
        }
        ReflectionTestUtils.setField(delivery, "resetUrl", "https://trusted.example.test/login");
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(delivery, "validateConfiguration"));
        ReflectionTestUtils.setField(delivery, "password", "");
        assertThrows(IllegalStateException.class, () -> ReflectionTestUtils.invokeMethod(delivery, "validateConfiguration"));
    }

    @Test void realSmtpConnectionFailureIsSanitizedAndNeverReportedAsSuccess() {
        var sender = new JavaMailSenderImpl();
        sender.setHost("127.0.0.1");
        sender.setPort(1);
        sender.getJavaMailProperties().setProperty("mail.smtp.connectiontimeout", "300");
        var delivery = configured(sender);
        var failure = assertThrows(IllegalStateException.class, () -> delivery.send("recipient@example.test", "private-token"));
        assertEquals("Password recovery SMTP delivery failed", failure.getMessage());
        assertNull(failure.getCause());
    }
}
