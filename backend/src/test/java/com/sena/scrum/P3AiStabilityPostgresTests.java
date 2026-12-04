package com.sena.scrum;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sena.scrum.ai.provider.AiProviderException;
import com.sena.scrum.ai.service.AiActionConfirmationService;
import com.sena.scrum.ai.service.AiUsageService;
import com.sena.scrum.model.entity.Project;
import com.sena.scrum.model.entity.ProjectMembership;
import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.enums.Role;
import com.sena.scrum.model.enums.ScrumRole;
import com.sena.scrum.repository.ProjectMembershipRepository;
import com.sena.scrum.repository.ProjectRepository;
import com.sena.scrum.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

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
        "agile.ai.provider=ollama",
        "agile.ai.ollama-enabled=false"
})
@EnabledIfEnvironmentVariable(named = "P3_ISOLATED_TEST", matches = "true")
@Transactional
class P3AiStabilityPostgresTests {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMembershipRepository memberships;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AiUsageService aiUsageService;
    @Autowired AiActionConfirmationService confirmationService;

    private String loginToken(String email, String rawPass) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", rawPass))))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    @DisplayName("AI Stability & Security HTTP on PostgreSQL: 503 when Ollama off, conversations persistence & isolation, documents/ZIP, confirmations, 429")
    void aiStabilitySecurityAndFallbackSuite() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String lower = suffix.toLowerCase();
        String rawPass = "P3-Ai-Pass-2026!";

        User owner = users.save(User.builder()
                .email("p3-ai-owner-" + lower + "@test.local").fullName("AI Owner")
                .passwordHash(passwordEncoder.encode(rawPass)).role(Role.ROLE_USER).globalRole("USER").build());
        User intruder = users.save(User.builder()
                .email("p3-ai-intruder-" + lower + "@test.local").fullName("AI Intruder")
                .passwordHash(passwordEncoder.encode(rawPass)).role(Role.ROLE_USER).globalRole("USER").build());

        Project ownProj = projects.save(Project.builder().code("AI" + suffix.substring(0, 4)).name("AI Own Project").build());
        memberships.save(ProjectMembership.builder().project(ownProj).user(owner).scrumRole(ScrumRole.SCRUM_MASTER).build());

        String ownerToken = loginToken(owner.getEmail(), rawPass);
        String intruderToken = loginToken(intruder.getEmail(), rawPass);

        // 1. Unauthenticated AI endpoints -> 401
        mockMvc.perform(get("/api/v1/ai/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/ai/conversations")).andExpect(status().isUnauthorized());

        // 2. AI disabled/unavailable -> /status returns configured=false, /chat returns 503, core Scrum /projects still works 200
        mockMvc.perform(get("/api/v1/ai/status").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));

        mockMvc.perform(post("/api/v1/ai/chat")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("prompt", "Hola", "mode", "FAST"))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_PROVIDER_NOT_CONFIGURED"));

        mockMvc.perform(post("/api/v1/ai/chat")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("prompt", "   "))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projects[0].id").value(ownProj.getId().intValue()));

        // 3. Conversation persistence in PostgreSQL + cross-user isolation (rename/delete/feedback)
        String convResp = mockMvc.perform(post("/api/v1/ai/conversations")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("projectId", ownProj.getId(), "title", "Sprint Analysis", "mode", "DEEP"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.id", not(emptyOrNullString())))
                .andReturn().getResponse().getContentAsString();
        String convId = json.readTree(convResp).get("conversation").get("id").asText();

        mockMvc.perform(get("/api/v1/ai/conversations")
                        .header("Authorization", "Bearer " + ownerToken)
                        .param("projectId", String.valueOf(ownProj.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversations[0].id").value(convId));

        // Intruder cannot rename or delete owner's conversation (404)
        mockMvc.perform(patch("/api/v1/ai/conversations/" + convId)
                        .header("Authorization", "Bearer " + intruderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", "Hijacked"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/ai/conversations/" + convId)
                        .header("Authorization", "Bearer " + intruderToken))
                .andExpect(status().isNotFound());

        // Owner can rename with valid title (blank -> 400) and delete
        mockMvc.perform(patch("/api/v1/ai/conversations/" + convId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", ""))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/v1/ai/conversations/" + convId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", "Renamed Analysis"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        // 4. Memory & Proactive deterministic alerts (no LLM cost)
        mockMvc.perform(put("/api/v1/ai/memory")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("proactiveEnabled", true, "preferredTone", "CONCISE"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/ai/proactive")
                        .header("Authorization", "Bearer " + ownerToken)
                        .param("projectId", String.valueOf(ownProj.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        mockMvc.perform(delete("/api/v1/ai/memory").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        // 5. Document validation: safe TXT succeeds, dangerous .exe rejected (400), malformed DOCX/ZIP rejected (400)
        MockMultipartFile safeTxt = new MockMultipartFile("file", "notes.txt", "text/plain",
                "Requisitos Scrum <script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/ai/documents/parse").file(safeTxt)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.document.fileName").value("notes.txt"));

        MockMultipartFile badExe = new MockMultipartFile("file", "payload.exe", "application/octet-stream", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/v1/ai/documents/parse").file(badExe)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());

        // Corrupt/non-ZIP DOCX -> 400; valid CSV -> 200
        MockMultipartFile corruptDocx = new MockMultipartFile("file", "broken.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "not-a-zip".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/ai/documents/parse").file(corruptDocx)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());

        MockMultipartFile safeCsv = new MockMultipartFile("file", "backlog.csv", "text/csv",
                "code,points\nHU-1,5".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/ai/documents/parse").file(safeCsv)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.document.extractedText", containsString("HU-1")));

        // 6. Action confirmation & cancellation (nonexistent confirmationId -> 404/400, cancel -> ok:false)
        mockMvc.perform(post("/api/v1/ai/actions/confirm")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("confirmationId", "missing-id"))))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(post("/api/v1/ai/actions/cancel")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("confirmationId", "missing-id"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false));

        // 7. Usage rate-limit 429 enforcement
        aiUsageService.acquirePermit(owner.getId());
        try {
            AiProviderException ex = assertThrows(AiProviderException.class, () -> aiUsageService.acquirePermit(owner.getId()));
            assertEquals(429, ex.getStatusCode());
        } finally {
            aiUsageService.releasePermit(owner.getId());
        }

        // Intruder cannot use owner's project context in /assist/tasks or /chat (403)
        mockMvc.perform(post("/api/v1/ai/assist/tasks")
                        .header("Authorization", "Bearer " + intruderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("projectId", ownProj.getId(), "contextText", "Intento ajeno"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/ai/chat")
                        .header("Authorization", "Bearer " + intruderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("projectId", ownProj.getId(), "prompt", "Resumen", "mode", "FAST"))))
                .andExpect(status().isForbidden());

        // Cleanup conversation
        mockMvc.perform(delete("/api/v1/ai/conversations/" + convId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        assertNotNull(confirmationService);
    }
}
