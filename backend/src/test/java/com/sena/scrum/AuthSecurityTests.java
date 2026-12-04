package com.sena.scrum;

import com.sena.scrum.model.dto.*;
import com.sena.scrum.model.entity.*;
import com.sena.scrum.model.enums.Role;
import com.sena.scrum.model.enums.ScrumRole;
import com.sena.scrum.repository.*;
import com.sena.scrum.security.*;
import com.sena.scrum.service.AuthService;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthSecurityTests {
    UserRepository users;
    PasswordResetTokenRepository tokens;
    PasswordEncoder encoder;
    JwtService jwt;
    PasswordResetDelivery delivery;
    AuthService service;
    User user;

    @BeforeEach void setUp() {
        users = mock(UserRepository.class);
        tokens = mock(PasswordResetTokenRepository.class);
        encoder = mock(PasswordEncoder.class);
        jwt = mock(JwtService.class);
        delivery = mock(PasswordResetDelivery.class);
        service = new AuthService(users, tokens, encoder, jwt, mock(AuthenticationManager.class), delivery, mock(com.sena.scrum.service.AuditLogService.class));
        user = User.builder().id(1L).email("user@example.test").fullName("Test User")
                .role(Role.ROLE_USER).passwordHash("old-hash").build();
    }

    @AfterEach void clearAuthentication() { SecurityContextHolder.clearContext(); }

    @Test void publicRegistrationIgnoresEveryPrivilegedRole() {
        when(encoder.encode(any())).thenReturn("encoded");
        when(users.save(any())).thenAnswer(invocation -> { User saved = invocation.getArgument(0); saved.setId(1L); return saved; });
        for (Role role : Role.values()) {
            AuthResponse response = service.register(RegisterRequest.builder().email("User@Example.Test ")
                    .fullName("Test User").password("Example-only-password").role(role).build());
            assertEquals(Role.ROLE_USER, response.getRole());
            assertEquals("user@example.test", response.getEmail());
        }
        ArgumentCaptor<User> created = ArgumentCaptor.forClass(User.class);
        verify(users, times(Role.values().length)).save(created.capture());
        assertTrue(created.getAllValues().stream().allMatch(u -> "USER".equals(u.getGlobalRole())));
    }

    @Test void administratorProvisioningRetainsRequestedRoleWithoutIssuingSession() {
        User admin = User.builder().role(Role.ROLE_ADMINISTRADOR).build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
        when(users.save(any())).thenAnswer(i -> { User u = i.getArgument(0); u.setId(2L); return u; });
        AuthResponse response = service.createUserByAdmin(RegisterRequest.builder().email("new@example.test")
                .fullName("New Admin").password("Example-only-password").role(Role.ROLE_ADMINISTRADOR).build());
        assertEquals(Role.ROLE_ADMINISTRADOR, response.getRole());
        assertNull(response.getToken());
        verifyNoInteractions(jwt);
    }

    @Test void serviceRejectsAnonymousAdministratorProvisioning() {
        assertThrows(AccessDeniedException.class, () -> service.createUserByAdmin(new RegisterRequest()));
        verifyNoInteractions(users, jwt);
    }

    @Test void projectMembershipCannotGrantGlobalAuthorities() {
        user.setMemberships(List.of(ProjectMembership.builder().scrumRole(ScrumRole.PRODUCT_OWNER).build(),
                ProjectMembership.builder().scrumRole(ScrumRole.SCRUM_MASTER).build()));
        assertEquals(List.of("ROLE_USER"), user.getAuthorities().stream().map(a -> a.getAuthority()).toList());
        user.setRole(Role.ROLE_PRODUCT_OWNER);
        assertEquals(List.of("ROLE_USER"), user.getAuthorities().stream().map(a -> a.getAuthority()).toList());
    }

    @Test void nonAdminCannotProvisionEvenWhenTheirProjectRoleIsManager() {
        user.setRole(Role.ROLE_SCRUM_MASTER);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        assertThrows(AccessDeniedException.class, () -> service.createUserByAdmin(new RegisterRequest()));
        verifyNoInteractions(users, jwt);
    }

    @Test void recoveryWithoutDeliveryIsGenericAndDoesNotIssueAnyToken() {
        Map<String, String> known = service.forgotPassword(new ForgotPasswordRequest("user@example.test"));
        Map<String, String> unknown = service.forgotPassword(new ForgotPasswordRequest("unknown@example.test"));
        assertEquals(known, unknown);
        assertEquals(Set.of("message"), known.keySet());
        verifyNoInteractions(tokens, users);
    }

    @Test void recoveryResponseNeverExposesTokenOrAccountExistence() throws Exception {
        when(delivery.isAvailable()).thenReturn(true);
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(users.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        Map<String, String> known = service.forgotPassword(new ForgotPasswordRequest(user.getEmail()));
        Map<String, String> unknown = service.forgotPassword(new ForgotPasswordRequest("unknown@example.test"));
        assertEquals(known, unknown);
        assertEquals(Set.of("message"), known.keySet());
        ArgumentCaptor<String> raw = ArgumentCaptor.forClass(String.class);
        verify(delivery).send(eq(user.getEmail()), raw.capture());
        assertEquals(32, Base64.getUrlDecoder().decode(raw.getValue()).length);
        ArgumentCaptor<PasswordResetToken> stored = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokens).save(stored.capture());
        assertEquals(hash(raw.getValue()), stored.getValue().getToken());
        assertFalse(known.toString().contains(raw.getValue()));
        assertFalse(stored.getValue().getToken().contains(raw.getValue()));
        assertTrue(stored.getValue().getExpiresAt().isBefore(OffsetDateTime.now().plusMinutes(16)));
        assertTrue(stored.getValue().getExpiresAt().isAfter(OffsetDateTime.now().plusMinutes(14)));
    }

    @Test void resetDisabledRejectsEvenPreviouslyIssuedToken() {
        assertThrows(ResponseStatusException.class, () -> service.resetPassword(new ResetPasswordRequest("old-token", "new-password")));
        verifyNoInteractions(tokens, users);
    }

    @Test void passwordResetUpdatesPasswordAndConsumesAllOutstandingTokens() throws Exception {
        String raw = "example-test-token";
        stubReset(raw, false, OffsetDateTime.now().plusMinutes(5));
        when(encoder.encode("new-password")).thenReturn("new-hash");
        service.resetPassword(new ResetPasswordRequest(raw, "new-password"));
        assertEquals("new-hash", user.getPasswordHash());
        verify(users).save(user);
        verify(tokens).invalidateForUser(user.getId());
        var order = inOrder(users, tokens);
        order.verify(tokens).findUserIdByToken(hash(raw));
        order.verify(users).findByIdForUpdate(user.getId());
        order.verify(tokens).findByTokenForUpdate(hash(raw));
    }

    @Test void consumedResetTokenIsRejectedWithoutChangingPassword() throws Exception {
        stubReset("used", true, OffsetDateTime.now().plusMinutes(5));
        assertThrows(ResponseStatusException.class, () -> service.resetPassword(new ResetPasswordRequest("used", "new-password")));
        verify(users, never()).save(any());
        verifyNoInteractions(encoder);
    }

    @Test void expiredResetTokenIsRejectedWithoutChangingPassword() throws Exception {
        stubReset("expired", false, OffsetDateTime.now().minusSeconds(1));
        assertThrows(ResponseStatusException.class, () -> service.resetPassword(new ResetPasswordRequest("expired", "new-password")));
        verify(users, never()).save(any());
        verifyNoInteractions(encoder);
    }

    @Test void rawLegacyResetTokensCannotBeLookedUp() throws Exception {
        when(delivery.isAvailable()).thenReturn(true);
        assertThrows(ResponseStatusException.class, () -> service.resetPassword(new ResetPasswordRequest("legacy", "new-password")));
        verify(tokens).findUserIdByToken(hash("legacy"));
        verify(tokens, never()).findByToken("legacy");
    }

    private void stubReset(String raw, boolean used, OffsetDateTime expires) throws Exception {
        when(delivery.isAvailable()).thenReturn(true);
        when(tokens.findUserIdByToken(hash(raw))).thenReturn(Optional.of(user.getId()));
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(tokens.findByTokenForUpdate(hash(raw))).thenReturn(Optional.of(PasswordResetToken.builder()
                .user(user).token(hash(raw)).used(used).expiresAt(expires).build()));
    }

    private String hash(String value) throws Exception {
        return "v1:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
