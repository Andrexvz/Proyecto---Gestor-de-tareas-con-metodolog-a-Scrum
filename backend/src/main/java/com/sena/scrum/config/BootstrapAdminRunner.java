package com.sena.scrum.config;

import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.enums.Role;
import com.sena.scrum.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Safely creates an initial administrator account in production only when
 * APP_BOOTSTRAP_ADMIN_EMAIL and APP_BOOTSTRAP_ADMIN_PASSWORD are explicitly provided
 * and the email does not already exist. Never uses a hardcoded default password.
 */
@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class BootstrapAdminRunner implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${APP_BOOTSTRAP_ADMIN_EMAIL:}")
    private String adminEmail;

    @Value("${APP_BOOTSTRAP_ADMIN_PASSWORD:}")
    private String adminPassword;

    @Value("${APP_BOOTSTRAP_ADMIN_NAME:Administrador}")
    private String adminName;

    @Override
    public void run(String... args) {
        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            return;
        }
        String normalizedEmail = adminEmail.trim().toLowerCase();
        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            return;
        }
        User admin = new User();
        admin.setEmail(normalizedEmail);
        admin.setFullName(adminName.isBlank() ? "Administrador" : adminName.trim());
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(Role.ROLE_ADMINISTRADOR);
        admin.setGlobalRole("ADMIN");
        admin.setTitle("Administrador");
        userRepository.save(admin);
        log.info("Initial production administrator account provisioned for {}", normalizedEmail);
    }
}
