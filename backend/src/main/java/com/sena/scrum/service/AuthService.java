package com.sena.scrum.service;

import com.sena.scrum.exception.BusinessRuleException;
import com.sena.scrum.exception.ResourceNotFoundException;
import com.sena.scrum.model.dto.*;
import com.sena.scrum.model.entity.PasswordResetToken;
import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.enums.Role;
import com.sena.scrum.repository.PasswordResetTokenRepository;
import com.sena.scrum.repository.UserRepository;
import com.sena.scrum.security.JwtService;
import com.sena.scrum.security.PasswordResetDelivery;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final PasswordResetDelivery resetDelivery;
    private final AuditLogService auditLogService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.getEmail());
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.getPassword()));
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new org.springframework.security.authentication.BadCredentialsException("Credenciales inválidas"));
        String token = jwtService.generateToken(user);
        auditLogService.logEvent(user, "USER_LOGIN", "USER", String.valueOf(user.getId()), "Inicio de sesión exitoso");
        return response(user, token);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        // Public registration never trusts a role supplied by a caller.
        User user = createUser(request, Role.ROLE_USER);
        auditLogService.logEvent(user, "USER_CREATED", "USER", String.valueOf(user.getId()), "Registro público de usuario");
        return response(user, jwtService.generateToken(user));
    }

    @Transactional
    public AuthResponse createUserByAdmin(RegisterRequest request) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getAuthorities().stream().noneMatch(a -> "ROLE_ADMINISTRADOR".equals(a.getAuthority()))) {
            throw new AccessDeniedException("Se requiere un administrador");
        }
        User user = createUser(request, request.getRole() == null ? Role.ROLE_USER : request.getRole());
        User actor = authentication.getPrincipal() instanceof User principal ? principal
                : userRepository.findByEmail(authentication.getName()).orElseThrow(() -> new AccessDeniedException("Administrador no encontrado"));
        auditLogService.logEvent(actor, "USER_CREATED", "USER", String.valueOf(user.getId()), "Alta administrativa de usuario");
        // Administrative provisioning must not issue a session impersonating the created user.
        return response(user, null);
    }

    private User createUser(RegisterRequest request, Role role) {
        String email = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new BusinessRuleException("Ya existe una cuenta registrada con ese correo");
        }
        return userRepository.save(User.builder().email(email).fullName(request.getFullName().trim())
                .passwordHash(passwordEncoder.encode(request.getPassword())).role(role)
                .globalRole(role == Role.ROLE_ADMINISTRADOR ? "ADMIN" : "USER")
                .title(request.getTitle()).build());
    }

    private AuthResponse response(User user, String token) {
        return AuthResponse.builder().token(token).type("Bearer").id(user.getId()).email(user.getEmail())
                .fullName(user.getFullName()).role(user.getRole()).globalRole(user.resolveEffectiveGlobalRole()).title(user.getTitle()).build();
    }

    @Transactional
    public Map<String, String> forgotPassword(ForgotPasswordRequest request) {
        Map<String, String> response = Map.of("message",
                "Si el correo está registrado y la recuperación está habilitada, recibirás las instrucciones de restablecimiento.");
        // Without a configured delivery provider no reset credential is created or exposed.
        if (!resetDelivery.isAvailable()) return response;
        userRepository.findByEmail(normalizeEmail(request.getEmail())).ifPresent(found -> {
            User user = userRepository.findByIdForUpdate(found.getId()).orElseThrow();
            byte[] bytes = new byte[32];
            secureRandom.nextBytes(bytes);
            String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            resetTokenRepository.invalidateForUser(user.getId());
            resetTokenRepository.save(PasswordResetToken.builder().user(user).token(hashToken(rawToken))
                    .expiresAt(OffsetDateTime.now().plusMinutes(15)).used(false).build());
            resetDelivery.send(user.getEmail(), rawToken);
        });
        return response;
    }

    @Transactional
    public Map<String, String> resetPassword(ResetPasswordRequest request) {
        if (!resetDelivery.isAvailable()) throw invalidResetToken();
        String hash = hashToken(request.getToken().trim());
        Long userId = resetTokenRepository.findUserIdByToken(hash).orElseThrow(this::invalidResetToken);
        // All resets for the same account serialize. Re-check after acquiring the account lock.
        User user = userRepository.findByIdForUpdate(userId).orElseThrow(this::invalidResetToken);
        PasswordResetToken token = resetTokenRepository.findByTokenForUpdate(hash).orElseThrow(this::invalidResetToken);
        if (Boolean.TRUE.equals(token.getUsed()) || !token.getExpiresAt().isAfter(OffsetDateTime.now())) {
            throw invalidResetToken();
        }
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        // One successful reset consumes all outstanding tokens for this account atomically.
        resetTokenRepository.invalidateForUser(user.getId());
        return Map.of("message", "Contraseña actualizada exitosamente. Ya puedes iniciar sesión con tu nueva clave");
    }

    private ResponseStatusException invalidResetToken() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token de recuperación inválido o expirado");
    }

    static String hashToken(String token) {
        try {
            return "v1:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    @Transactional(readOnly = true)
    public User getCurrentUser(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
    }

    public void logout(String token) { jwtService.revoke(token); }

    private String normalizeEmail(String email) { return email.toLowerCase(Locale.ROOT).trim(); }
}
