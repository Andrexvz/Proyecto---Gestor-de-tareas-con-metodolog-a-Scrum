package com.sena.scrum.security;

import com.sena.scrum.repository.RevokedJwtTokenRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.crypto.Mac;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.MessageDigest;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class JwtService {
    private final RevokedJwtTokenRepository revokedTokens;
    @Value("${security.jwt.secret-key}")
    private String secretKey;
    @Value("${security.jwt.expiration-time:86400000}")
    private long jwtExpiration;

    @PostConstruct
    void validateConfiguration() {
        getSignInKey();
        if (jwtExpiration <= 0) throw new IllegalStateException("JWT expiration must be positive");
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> resolver) {
        return resolver.apply(extractAllClaims(token));
    }

    public String generateToken(UserDetails user) {
        return generateToken(new HashMap<>(), user);
    }

    public String generateToken(Map<String, Object> extraClaims, UserDetails user) {
        return Jwts.builder().setClaims(extraClaims)
                .setSubject(user.getUsername()).setId(UUID.randomUUID().toString())
                .claim("credentialVersion", credentialVersion(user))
                .setIssuedAt(new Date()).setExpiration(new Date(System.currentTimeMillis() + jwtExpiration))
                .signWith(getSignInKey(), SignatureAlgorithm.HS256).compact();
    }

    public boolean isTokenValid(String token, UserDetails user) {
        Claims claims = extractAllClaims(token);
        String version = claims.get("credentialVersion", String.class);
        return user.getUsername().equals(claims.getSubject())
                && claims.getExpiration() != null && claims.getExpiration().after(new Date())
                && claims.getId() != null && !revokedTokens.existsById(claims.getId())
                && version != null && MessageDigest.isEqual(version.getBytes(StandardCharsets.UTF_8),
                    credentialVersion(user).getBytes(StandardCharsets.UTF_8))
                && user.isEnabled() && user.isAccountNonLocked() && user.isAccountNonExpired()
                && user.isCredentialsNonExpired();
    }

    @Transactional
    public void revoke(String token) {
        Claims claims = extractAllClaims(token);
        if (claims.getId() != null && claims.getExpiration() != null) {
            revokedTokens.revoke(claims.getId(), claims.getExpiration().toInstant().atOffset(ZoneOffset.UTC));
        }
    }

    private String credentialVersion(UserDetails user) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(getSignInKey());
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(
                    ("credential-version:" + user.getUsername() + ":" + user.getPassword())
                            .getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to verify credential version", ex);
        }
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder().setSigningKey(getSignInKey()).build().parseClaimsJws(token).getBody();
    }

    private Key getSignInKey() {
        try {
            byte[] bytes = Decoders.BASE64.decode(secretKey);
            if (bytes.length < 32) throw new IllegalArgumentException();
            return Keys.hmacShaKeyFor(bytes);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("JWT_SECRET must be Base64 with at least 32 random bytes");
        }
    }
}