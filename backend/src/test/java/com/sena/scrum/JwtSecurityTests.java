package com.sena.scrum;

import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.enums.Role;
import com.sena.scrum.repository.RevokedJwtTokenRepository;
import com.sena.scrum.security.JwtService;
import io.jsonwebtoken.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.security.SecureRandom;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtSecurityTests {
    JwtService jwt;
    RevokedJwtTokenRepository revoked;
    User user;

    @BeforeEach void setUp() {
        revoked = mock(RevokedJwtTokenRepository.class);
        jwt = new JwtService(revoked);
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        ReflectionTestUtils.setField(jwt, "secretKey", Base64.getEncoder().encodeToString(key));
        ReflectionTestUtils.setField(jwt, "jwtExpiration", 86400000L);
        user = User.builder().email("user@example.test").passwordHash("test-hash").role(Role.ROLE_USER).build();
    }

    @Test void signedTokenHasUniqueIdAndValidExpiration() {
        String first = jwt.generateToken(user);
        String second = jwt.generateToken(user);
        assertNotEquals(first, second);
        assertTrue(jwt.isTokenValid(first, user));
        assertEquals(user.getEmail(), jwt.extractUsername(first));
        long lifetime = jwt.extractClaim(first, claims -> claims.getExpiration().getTime() - claims.getIssuedAt().getTime());
        assertEquals(86400000L, lifetime);
    }

    @Test void passwordChangeImmediatelyInvalidatesExistingTokens() {
        String token = jwt.generateToken(user);
        user.setPasswordHash("new-hash");
        assertFalse(jwt.isTokenValid(token, user));
        assertTrue(jwt.isTokenValid(jwt.generateToken(user), user));
    }

    @Test void logoutPersistsRevocationAndRejectedTokensCannotBeReused() {
        String token = jwt.generateToken(user);
        String id = jwt.extractClaim(token, Claims::getId);
        jwt.revoke(token);
        verify(revoked).revoke(eq(id), any());
        when(revoked.existsById(id)).thenReturn(true);
        assertFalse(jwt.isTokenValid(token, user));
    }

    @Test void expiredTokenIsRejected() {
        ReflectionTestUtils.setField(jwt, "jwtExpiration", -1000L);
        String token = jwt.generateToken(user);
        assertThrows(ExpiredJwtException.class, () -> jwt.isTokenValid(token, user));
    }

    @Test void tamperedSignatureIsRejected() {
        String token = jwt.generateToken(user);
        int signature = token.lastIndexOf('.') + 1;
        String tampered = token.substring(0, signature) + (token.charAt(signature) == 'A' ? 'B' : 'A') + token.substring(signature + 1);
        assertThrows(JwtException.class, () -> jwt.isTokenValid(tampered, user));
    }

    @Test void otherUserCannotUseToken() {
        String token = jwt.generateToken(user);
        user.setEmail("other@example.test");
        assertFalse(jwt.isTokenValid(token, user));
    }

    @Test void weakOrMissingSigningSecretFailsClosed() {
        ReflectionTestUtils.setField(jwt, "secretKey", "");
        assertThrows(IllegalStateException.class, () -> jwt.generateToken(user));
        ReflectionTestUtils.setField(jwt, "secretKey", null);
        assertThrows(IllegalStateException.class, () -> jwt.generateToken(user));
    }
}
