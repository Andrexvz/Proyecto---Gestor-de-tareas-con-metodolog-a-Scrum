package com.sena.scrum;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.enums.Role;
import com.sena.scrum.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:55434/scrum_block4_isolated",
        "spring.datasource.username=block4_test",
        "spring.datasource.password=${BLOCK4_TEST_PASSWORD}",
        "security.jwt.secret-key=${BLOCK4_TEST_JWT}",
        "app.password-reset.enabled=false",
        "app.cors.allowed-origins=http://localhost:5173"
})
@EnabledIfEnvironmentVariable(named = "P3_ISOLATED_TEST", matches = "true")
@Transactional
class P3FunctionalSecurityPostgresTests {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwordEncoder;

    @Value("${security.jwt.secret-key}")
    String jwtSecret;

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", not(emptyOrNullString())))
                .andReturn();
        JsonNode node = json.readTree(result.getResponse().getContentAsString());
        return node.get("token").asText();
    }

    @Test
    @DisplayName("Security HTTP: auth, privilege escalation, JWT expiration/revocation, CORS, and IDOR isolation on PostgreSQL")
    void fullHttpSecurityAndIsolationSuite() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String lower = suffix.toLowerCase();
        String adminEmail = "p3-admin-" + lower + "@test.local";
        String poEmail = "p3-po-" + lower + "@test.local";
        String devEmail = "p3-dev-" + lower + "@test.local";
        String outsiderEmail = "p3-outsider-" + lower + "@test.local";
        String rawPass = "P3-Secure-Pass-2026!";

        // Seed only one initial ADMIN directly in DB to bootstrap; create other users via real endpoints
        User admin = users.save(User.builder()
                .email(adminEmail)
                .fullName("P3 Admin")
                .passwordHash(passwordEncoder.encode(rawPass))
                .role(Role.ROLE_ADMINISTRADOR)
                .globalRole("ADMIN")
                .build());

        // 1. Unauthenticated access must fail with 401
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(status().isUnauthorized());

        // 2. Public registration ignores privileged role (prevents privilege escalation)
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "email", outsiderEmail,
                                "fullName", "Public Outsider",
                                "password", rawPass,
                                "role", "ROLE_ADMINISTRADOR"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ROLE_USER"))
                .andExpect(jsonPath("$.globalRole").value("USER"));

        // 3. Invalid login returns 401
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", adminEmail, "password", "Wrong-Password-123"))))
                .andExpect(status().isUnauthorized());

        // 4. Forgot password returns generic 200 without leaking token or account existence
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "nonexistent-" + suffix + "@test.local"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resetToken").doesNotExist());

        // 5. CORS preflight: trusted origin allowed, untrusted origin not echoed
        mockMvc.perform(options("/api/v1/projects")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mockMvc.perform(options("/api/v1/projects")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));

        // 6. Login as ADMIN and OUTSIDER
        String adminToken = loginAndGetToken(adminEmail, rawPass);
        String outsiderToken = loginAndGetToken(outsiderEmail, rawPass);

        // 7. Non-admin cannot create users via /api/v1/users (403); Admin can (201)
        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "email", poEmail,
                                "fullName", "P3 Product Owner",
                                "password", rawPass,
                                "role", "ROLE_PRODUCT_OWNER"
                        ))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "email", poEmail,
                                "fullName", "P3 Product Owner",
                                "password", rawPass,
                                "role", "ROLE_PRODUCT_OWNER"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email").value(poEmail));

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "email", devEmail,
                                "fullName", "P3 Developer",
                                "password", rawPass,
                                "role", "ROLE_DEVELOPER"
                        ))))
                .andExpect(status().isCreated());

        // 8. User directory never exposes passwordHash
        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users[0].passwordHash").doesNotExist());

        // 9. Tampered & Expired JWT rejected with 401
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());

        String expiredJwt = Jwts.builder()
                .setSubject(adminEmail)
                .setIssuedAt(new Date(System.currentTimeMillis() - 120_000))
                .setExpiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + expiredJwt))
                .andExpect(status().isUnauthorized());

        // 10. Logout revokes JWT immediately
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isUnauthorized());

        // 11. Cross-project isolation (IDOR): Admin creates Project A & B; Dev only in A
        String projAResp = mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("code", "P3A" + suffix.substring(0, 4), "name", "Project A", "description", "Desc A"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long projectAId = json.readTree(projAResp).get("project").get("id").asLong();

        String projBResp = mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("code", "P3B" + suffix.substring(0, 4), "name", "Project B", "description", "Desc B"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long projectBId = json.readTree(projBResp).get("project").get("id").asLong();

        User devUser = users.findByEmail(devEmail).orElseThrow();
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/memberships")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("userId", devUser.getId(), "scrumRole", "DEVELOPER"))))
                .andExpect(status().isCreated());

        String devToken = loginAndGetToken(devEmail, rawPass);

        // Dev sees Project A, NOT Project B, and gets 403 on Project B workspace & delete
        mockMvc.perform(get("/api/v1/projects")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projects[*].id", hasItem((int) projectAId)))
                .andExpect(jsonPath("$.projects[*].id", not(hasItem((int) projectBId))));

        mockMvc.perform(get("/api/v1/projects/" + projectBId + "/workspace")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/projects/" + projectAId)
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());

        assertNotNull(admin.getId());
    }

    @Test
    @DisplayName("Functional HTTP E2E on PostgreSQL: Epics, Backlog, Stories, Sprints, Kanban, Comments, Impediments, Notifications, Audit, Metrics")
    void fullScrumLifecycleHttpOnPostgres() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String lower = suffix.toLowerCase();
        String rawPass = "P3-Func-Pass-2026!";

        User admin = users.save(User.builder()
                .email("p3-fadmin-" + lower + "@test.local").fullName("Func Admin")
                .passwordHash(passwordEncoder.encode(rawPass)).role(Role.ROLE_ADMINISTRADOR).globalRole("ADMIN").build());
        User po = users.save(User.builder()
                .email("p3-fpo-" + lower + "@test.local").fullName("Func PO")
                .passwordHash(passwordEncoder.encode(rawPass)).role(Role.ROLE_USER).globalRole("USER").build());
        User sm = users.save(User.builder()
                .email("p3-fsm-" + lower + "@test.local").fullName("Func SM")
                .passwordHash(passwordEncoder.encode(rawPass)).role(Role.ROLE_USER).globalRole("USER").build());
        User dev = users.save(User.builder()
                .email("p3-fdev-" + lower + "@test.local").fullName("Func Dev")
                .passwordHash(passwordEncoder.encode(rawPass)).role(Role.ROLE_USER).globalRole("USER").build());

        String adminToken = loginAndGetToken(admin.getEmail(), rawPass);
        String poToken = loginAndGetToken(po.getEmail(), rawPass);
        String smToken = loginAndGetToken(sm.getEmail(), rawPass);
        String devToken = loginAndGetToken(dev.getEmail(), rawPass);

        // 1. Create Project & Assign PO, SM, DEV
        long projectId = json.readTree(mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("code", "F" + suffix.substring(0, 5), "name", "Lifecycle Project", "description", "E2E"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("project").get("id").asLong();

        for (Map.Entry<Long, String> m : Map.of(po.getId(), "PRODUCT_OWNER", sm.getId(), "SCRUM_MASTER", dev.getId(), "DEVELOPER").entrySet()) {
            mockMvc.perform(post("/api/v1/projects/" + projectId + "/memberships")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("userId", m.getKey(), "scrumRole", m.getValue()))))
                    .andExpect(status().isCreated());
        }

        // 2. Epics CRUD
        long epicId = json.readTree(mockMvc.perform(post("/api/v1/projects/" + projectId + "/epics")
                        .header("Authorization", "Bearer " + poToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Auth Epic", "description", "Security", "colorHex", "#2563EB"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("epic").get("id").asLong();

        mockMvc.perform(patch("/api/v1/epics/" + epicId)
                        .header("Authorization", "Bearer " + poToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Auth Epic Updated", "description", "Updated", "colorHex", "#1D4ED8"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.epic.name").value("Auth Epic Updated"));

        // 3. Input Validation negative test: blank story title -> 400
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/stories")
                        .header("Authorization", "Bearer " + poToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", "", "storyPoints", 5))))
                .andExpect(status().isBadRequest());

        // 4. Create 2 User Stories in Product Backlog
        long storyDoneId = json.readTree(mockMvc.perform(post("/api/v1/projects/" + projectId + "/stories")
                        .header("Authorization", "Bearer " + poToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "title", "Implement Login",
                                "description", "JWT login flow",
                                "priority", "HIGH",
                                "storyPoints", 5,
                                "epicId", epicId
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("story").get("id").asLong();

        long storyCarryId = json.readTree(mockMvc.perform(post("/api/v1/projects/" + projectId + "/stories")
                        .header("Authorization", "Bearer " + poToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "title", "Implement Dashboard",
                                "description", "Metrics cards",
                                "priority", "MEDIUM",
                                "storyPoints", 3
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("story").get("id").asLong();

        mockMvc.perform(get("/api/v1/stories/project/" + projectId + "/product-backlog")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Delete Epic and ensure story remains intact without epic
        mockMvc.perform(delete("/api/v1/epics/" + epicId)
                        .header("Authorization", "Bearer " + poToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/stories/" + storyDoneId)
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.epic").value(nullValue()));

        // 5. Create 2 Sprints, assign stories to Sprint 1, enforce single-active-sprint rule
        long sprint1Id = json.readTree(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sprints")
                        .header("Authorization", "Bearer " + smToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Sprint 1",
                                "goal", "Deliver login",
                                "startDate", LocalDate.now().toString(),
                                "endDate", LocalDate.now().plusDays(14).toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("sprint").get("id").asLong();

        long sprint2Id = json.readTree(mockMvc.perform(post("/api/v1/projects/" + projectId + "/sprints")
                        .header("Authorization", "Bearer " + smToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Sprint 2",
                                "goal", "Next",
                                "startDate", LocalDate.now().plusDays(15).toString(),
                                "endDate", LocalDate.now().plusDays(29).toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("sprint").get("id").asLong();

        for (long sid : new long[]{storyDoneId, storyCarryId}) {
            mockMvc.perform(patch("/api/v1/stories/" + sid + "/sprint")
                            .header("Authorization", "Bearer " + smToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("sprintId", sprint1Id))))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/v1/sprints/" + sprint1Id + "/start")
                        .header("Authorization", "Bearer " + smToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sprint.status").value("ACTIVE"));

        mockMvc.perform(post("/api/v1/sprints/" + sprint2Id + "/start")
                        .header("Authorization", "Bearer " + smToken))
                .andExpect(status().is4xxClientError());

        // 6. Tasks, Kanban transitions, Comments, Impediments
        long taskId = json.readTree(mockMvc.perform(post("/api/v1/stories/" + storyDoneId + "/tasks")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "description", "Build JWT filter",
                                "assignedToId", dev.getId()
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("task").get("id").asLong();

        long extraTaskId = json.readTree(mockMvc.perform(post("/api/v1/stories/" + storyCarryId + "/tasks")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("description", "Temporary task"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("task").get("id").asLong();

        for (String nextStatus : new String[]{"IN_PROGRESS", "TESTING", "DONE"}) {
            mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/kanban-status")
                            .header("Authorization", "Bearer " + devToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("status", nextStatus))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value(nextStatus));
        }

        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/comments")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("content", "Verified JWT expiration handling."))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comment.content").value("Verified JWT expiration handling."));

        long impId = json.readTree(mockMvc.perform(post("/api/v1/tasks/" + taskId + "/impediments")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("description", "Waiting on test key"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("impediment").get("id").asLong();

        // Developer cannot resolve impediment (only SM); SM can resolve
        mockMvc.perform(patch("/api/v1/impediments/" + impId + "/resolve")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("resolutionComment", "Attempt"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/impediments/" + impId + "/resolve")
                        .header("Authorization", "Bearer " + smToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("resolutionComment", "Key provisioned"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.impediment.status").value("RESOLVED"));

        // Mark storyDone completed, delete extraTask
        mockMvc.perform(patch("/api/v1/stories/" + storyDoneId)
                        .header("Authorization", "Bearer " + poToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("isCompleted", true))))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/tasks/" + extraTaskId)
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        // 7. Close Sprint 1 and verify real velocity & workspace metrics
        mockMvc.perform(post("/api/v1/sprints/" + sprint1Id + "/close")
                        .header("Authorization", "Bearer " + smToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("targetSprintId", sprint2Id))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.deliveredPoints").value(5))
                .andExpect(jsonPath("$.summary.plannedPoints").value(8));

        mockMvc.perform(get("/api/v1/projects/" + projectId + "/workspace")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics[0].historicalSnapshot").value(true))
                .andExpect(jsonPath("$.metrics[0].plannedPoints").value(8))
                .andExpect(jsonPath("$.metrics[0].completedPoints").value(5))
                .andExpect(jsonPath("$.metrics[0].totalStories").value(1))
                .andExpect(jsonPath("$.metrics[0].completedStories").value(1))
                .andExpect(jsonPath("$.tasks", hasSize(1)))
                .andExpect(jsonPath("$.tasks[0].status").value("DONE"));

        // 8. Mi Trabajo & Notifications
        mockMvc.perform(get("/api/v1/users/me/tasks")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks[0].id").value((int) taskId));

        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notifications", not(empty())));

        mockMvc.perform(post("/api/v1/notifications/read")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 9. Audit Logs: DEV forbidden (403), SM allowed (200)
        mockMvc.perform(get("/api/v1/audit-logs")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/audit-logs")
                        .header("Authorization", "Bearer " + smToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auditLogs", not(empty())));
    }
}
