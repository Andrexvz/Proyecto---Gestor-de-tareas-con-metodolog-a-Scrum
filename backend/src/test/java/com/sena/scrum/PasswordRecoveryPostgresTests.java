package com.sena.scrum;

import com.sena.scrum.model.dto.*;
import com.sena.scrum.repository.*;
import com.sena.scrum.service.AuthService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:postgresql://127.0.0.1:55435/scrum_recovery_isolated",
    "spring.datasource.username=recovery_test",
    "spring.datasource.password=${RECOVERY_TEST_DB_PASSWORD}",
    "security.jwt.secret-key=${RECOVERY_TEST_JWT}",
    "app.password-reset.enabled=true",
    "app.password-reset.from=sender@example.test",
    "app.password-reset.reset-url=https://recovery.example.test/login",
    "spring.mail.username=sender@example.test",
    "spring.mail.password=test-only",
    "spring.mail.test-connection=false",
    "management.health.mail.enabled=false",
    "agile.ai.ollama-enabled=false"
})
@EnabledIfEnvironmentVariable(named = "RECOVERY_ISOLATED_TEST", matches = "true")
class PasswordRecoveryPostgresTests {
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired PasswordResetTokenRepository tokens;
    @Autowired MockMvc mvc;
    @MockBean JavaMailSender sender;
    private final List<MimeMessage> messages = Collections.synchronizedList(new ArrayList<>());
    private String email;

    @BeforeEach void setup() {
        messages.clear();
        when(sender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        doAnswer(inv -> { messages.add(inv.getArgument(0)); return null; }).when(sender).send(any(MimeMessage.class));
        email = "recovery-" + UUID.randomUUID() + "@example.test";
        auth.register(RegisterRequest.builder().email(email).fullName("Recovery Test")
                .password("OldPassword!123").build());
    }

    private String issueToken() throws Exception {
        var response = auth.forgotPassword(new ForgotPasswordRequest(email));
        MimeMessage message = messages.get(messages.size() - 1);
        var out = new ByteArrayOutputStream();
        message.writeTo(out);
        String mime = out.toString(StandardCharsets.UTF_8);
        // Inspect decoded plain alternative (MIME wire representation may be quoted-printable).
        var mixed = (jakarta.mail.Multipart) message.getContent();
        var related = (jakarta.mail.Multipart) mixed.getBodyPart(0).getContent();
        var alternative = (jakarta.mail.Multipart) related.getBodyPart(0).getContent();
        String plain = (String) alternative.getBodyPart(0).getContent();
        String html = (String) alternative.getBodyPart(1).getContent();
        var match = Pattern.compile("https://recovery.example.test/login#reset-token=([A-Za-z0-9_-]{43})").matcher(plain);
        assertTrue(match.find());
        String raw = match.group(1);
        assertTrue(html.contains("Agile Velocity"));
        assertTrue(html.contains("href=\"https://recovery.example.test/login#reset-token=" + raw));
        assertFalse(response.toString().contains(raw));
        assertTrue(mime.contains("multipart/"));
        assertTrue(tokens.findByToken(raw).isEmpty());
        return raw;
    }

    @Test void resetThenLoginRejectsOldPasswordAndReusedOrInvalidToken() throws Exception {
        String raw = issueToken();
        mvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + raw + "\",\"newPassword\":\"NewPassword!456\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").doesNotExist());
        assertNotNull(auth.login(new LoginRequest(email, "NewPassword!456")).getToken());
        assertThrows(org.springframework.security.core.AuthenticationException.class,
                () -> auth.login(new LoginRequest(email, "OldPassword!123")));
        assertThrows(ResponseStatusException.class, () -> auth.resetPassword(new ResetPasswordRequest(raw, "AnotherPass!123")));
        assertThrows(ResponseStatusException.class, () -> auth.resetPassword(new ResetPasswordRequest("invalid", "AnotherPass!123")));
    }

    @Test void expiredAndSupersededTokensAreRejected() throws Exception {
        String raw = issueToken();
        String second = issueToken();
        assertThrows(ResponseStatusException.class, () -> auth.resetPassword(new ResetPasswordRequest(raw, "NewPassword!456")));
        var user = users.findByEmail(email).orElseThrow();
        var stored = tokens.findAll().stream().filter(t -> t.getUser().getId().equals(user.getId()) && !t.getUsed()).findFirst().orElseThrow();
        stored.setExpiresAt(OffsetDateTime.now().minusMinutes(1));
        tokens.saveAndFlush(stored);
        assertThrows(ResponseStatusException.class, () -> auth.resetPassword(new ResetPasswordRequest(second, "NewPassword!456")));
        assertNotNull(auth.login(new LoginRequest(email, "OldPassword!123")).getToken());
    }

    @Test void smtpFailureRollsBackNewTokenAndPreservesPreviousValidToken() throws Exception {
        String previous = issueToken();
        long before = tokens.count();
        doThrow(new MailSendException("private SMTP content")).when(sender).send(any(MimeMessage.class));
        var failure = assertThrows(IllegalStateException.class, () -> auth.forgotPassword(new ForgotPasswordRequest(email)));
        assertNull(failure.getCause());
        assertFalse(failure.getMessage().contains("private"));
        assertEquals(before, tokens.count());
        auth.resetPassword(new ResetPasswordRequest(previous, "NewPassword!456"));
    }

    @Test void concurrentResetConsumesTokenExactlyOnce() throws Exception {
        String raw = issueToken();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var start = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<Boolean> reset = () -> {
                start.await();
                try { auth.resetPassword(new ResetPasswordRequest(raw, "ConcurrentPass!123")); return true; }
                catch (ResponseStatusException ex) { return false; }
            };
            var first = pool.submit(reset);
            var second = pool.submit(reset);
            start.countDown();
            assertNotEquals(first.get(), second.get());
        } finally { pool.shutdownNow(); }
    }

    @Test void publicRequestsAcceptKnownAndUnknownWithSameBody() throws Exception {
        var known = mvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}")).andExpect(status().isAccepted()).andReturn();
        var unknown = mvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"missing@example.test\"}")).andExpect(status().isAccepted()).andReturn();
        assertEquals(known.getResponse().getContentAsString(), unknown.getResponse().getContentAsString());
        verify(sender, timeout(5000)).send(any(MimeMessage.class));
    }
}
