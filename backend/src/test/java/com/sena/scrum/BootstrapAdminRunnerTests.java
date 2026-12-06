package com.sena.scrum;

import com.sena.scrum.config.BootstrapAdminRunner;
import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.enums.Role;
import com.sena.scrum.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BootstrapAdminRunnerTests {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void doesNothingWhenEnvVarsAreBlank() {
        BootstrapAdminRunner runner = new BootstrapAdminRunner(userRepository, passwordEncoder);
        ReflectionTestUtils.setField(runner, "adminEmail", "");
        ReflectionTestUtils.setField(runner, "adminPassword", "");

        runner.run();

        verifyNoInteractions(userRepository, passwordEncoder);
    }

    @Test
    void createsAdminWhenMissingAndSkipsWhenAlreadyPresent() {
        BootstrapAdminRunner runner = new BootstrapAdminRunner(userRepository, passwordEncoder);
        ReflectionTestUtils.setField(runner, "adminEmail", "Admin@Example.com");
        ReflectionTestUtils.setField(runner, "adminPassword", "StrongPass!234");
        ReflectionTestUtils.setField(runner, "adminName", "Admin Prod");

        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("StrongPass!234")).thenReturn("$2a$10$encoded");

        runner.run();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals("admin@example.com", captor.getValue().getEmail());
        assertEquals(Role.ROLE_ADMINISTRADOR, captor.getValue().getRole());
        assertEquals("ADMIN", captor.getValue().getGlobalRole());
        assertEquals("ADMIN", captor.getValue().resolveEffectiveGlobalRole());
        assertEquals("$2a$10$encoded", captor.getValue().getPasswordHash());

        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(captor.getValue()));
        runner.run();
        verify(userRepository, times(1)).save(any());
    }

    @Test
    void resolveEffectiveGlobalRoleRecognizesLegacyAdminAndPreventsNonAdminEscalation() {
        User legacyAdmin = User.builder()
                .email("legacy-admin@example.com")
                .role(Role.ROLE_ADMINISTRADOR)
                .globalRole("USER")
                .build();
        assertEquals("ADMIN", legacyAdmin.resolveEffectiveGlobalRole());

        User regularDev = User.builder()
                .email("dev@example.com")
                .role(Role.ROLE_DEVELOPER)
                .globalRole("USER")
                .build();
        assertEquals("USER", regularDev.resolveEffectiveGlobalRole());
    }
}
