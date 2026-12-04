package com.sena.scrum.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sena.scrum.ai.entity.*;
import com.sena.scrum.ai.model.AiMode;
import com.sena.scrum.ai.repository.*;
import com.sena.scrum.service.ProjectAuthorizationService;
import lombok.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.*;

/** PostgreSQL is required. No file-backed fallback is available in application runtime. */
@Service
@RequiredArgsConstructor
public class AiConversationStore {
    private final ObjectMapper objectMapper;
    private final AiConversationRepository conversationRepo;
    private final AiMessageRepository messageRepo;
    private final AiUserPreferencesRepository preferencesRepo;
    private final ProjectAuthorizationService authorization;

    private void requireOwner(Long userId) {
        if (!Objects.equals(authorization.currentUser().getId(), userId)) {
            throw new AccessDeniedException("Conversacion no autorizada");
        }
    }

    private boolean canReadProject(Long projectId) {
        return projectId == null || authorization.canRead(projectId);
    }

    private Optional<AiConversationEntity> authorizedConversation(Long userId, String id) {
        requireOwner(userId);
        var found = conversationRepo.findByIdAndUserId(id, userId);
        found.ifPresent(c -> { if (c.getProjectId() != null) authorization.requireRead(c.getProjectId()); });
        return found;
    }

    @Transactional
    public AiConversation createConversation(Long userId, Long projectId, String title, AiMode mode, boolean temporary) {
        requireOwner(userId);
        if (projectId != null) authorization.requireRead(projectId);
        OffsetDateTime now = OffsetDateTime.now();
        var entity = AiConversationEntity.builder().id("conv_" + UUID.randomUUID().toString().replace("-", ""))
                .userId(userId).projectId(projectId).title(title == null || title.isBlank() ? "Nueva conversaci?n" : truncate(title, 200))
                .mode((mode == null ? AiMode.AUTO : mode).name()).temporaryChat(temporary).createdAt(now).updatedAt(now).build();
        if (!temporary) conversationRepo.save(entity);
        return AiConversation.builder().id(entity.getId()).userId(userId).projectId(projectId).title(entity.getTitle())
                .mode(mode == null ? AiMode.AUTO : mode).temporary(temporary).messages(new ArrayList<>())
                .createdAt(now.toString()).updatedAt(now.toString()).build();
    }

    @Transactional(readOnly = true)
    public List<AiConversation> listConversations(Long userId, Long projectId, String search) {
        requireOwner(userId);
        if (projectId != null) authorization.requireRead(projectId);
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        return conversationRepo.findByUserIdOrderByUpdatedAtDesc(userId).stream()
                .filter(c -> canReadProject(c.getProjectId()))
                .filter(c -> projectId == null || Objects.equals(c.getProjectId(), projectId) || c.getProjectId() == null)
                .map(this::toDtoWithMessages)
                .filter(c -> query.isEmpty() || c.getTitle().toLowerCase(Locale.ROOT).contains(query)
                        || c.getMessages().stream().anyMatch(m -> m.getContent().toLowerCase(Locale.ROOT).contains(query)))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<AiConversation> getConversation(Long userId, String id) {
        return authorizedConversation(userId, id).map(this::toDtoWithMessages);
    }

    @Transactional
    public void appendMessages(Long userId, String id, AiMessage userMsg, AiMessage assistantMsg) {
        authorizedConversation(userId, id).ifPresent(conv -> {
            OffsetDateTime now = OffsetDateTime.now();
            messageRepo.save(toEntity(id, userMsg, now));
            messageRepo.save(toEntity(id, assistantMsg, now.plusNanos(1000)));
            if ("Nueva conversaci?n".equals(conv.getTitle()) && userMsg.getContent() != null) {
                conv.setTitle(truncate(userMsg.getContent(), 54));
            }
            conv.setUpdatedAt(now);
            conversationRepo.save(conv);
        });
    }

    @Transactional
    public boolean renameConversation(Long userId, String id, String title) {
        var found = authorizedConversation(userId, id);
        if (found.isEmpty()) return false;
        found.get().setTitle(truncate(title, 200));
        found.get().setUpdatedAt(OffsetDateTime.now());
        conversationRepo.save(found.get());
        return true;
    }

    @Transactional
    public boolean deleteConversation(Long userId, String id) {
        var found = authorizedConversation(userId, id);
        if (found.isEmpty()) return false;
        conversationRepo.delete(found.get());
        return true;
    }

    @Transactional
    public boolean setMessageFeedback(Long userId, String conversationId, String messageId, String feedback) {
        if (authorizedConversation(userId, conversationId).isEmpty()) return false;
        if (feedback != null && !Set.of("up", "down").contains(feedback)) throw new IllegalArgumentException("Feedback invalido");
        return messageRepo.findById(messageId).map(m -> {
            if (!Objects.equals(m.getConversationId(), conversationId)) return false;
            m.setFeedback(feedback);
            messageRepo.save(m);
            return true;
        }).orElse(false);
    }

    private AiConversation toDtoWithMessages(AiConversationEntity entity) {
        List<AiMessage> msgs = messageRepo.findByConversationIdOrderByCreatedAtAsc(entity.getId()).stream()
                .map(m -> AiMessage.builder()
                        .id(m.getId())
                        .role(m.getRole())
                        .content(m.getContent())
                        .modeUsed(m.getModeUsed())
                        .provider(m.getProvider())
                        .model(m.getModel())
                        .feedback(m.getFeedback())
                        .createdAt(m.getCreatedAt() != null ? m.getCreatedAt().toString() : null)
                        .build())
                .toList();
        AiMode mode = AiMode.AUTO;
        try { mode = AiMode.valueOf(entity.getMode()); } catch (Exception ignored) {}
        return AiConversation.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .projectId(entity.getProjectId())
                .title(entity.getTitle())
                .mode(mode)
                .summary(entity.getSummary())
                .temporary(entity.isTemporaryChat())
                .messages(msgs)
                .createdAt(entity.getCreatedAt() != null ? entity.getCreatedAt().toString() : "")
                .updatedAt(entity.getUpdatedAt() != null ? entity.getUpdatedAt().toString() : "")
                .build();
    }

    private AiMessageEntity toEntity(String convId, AiMessage msg, OffsetDateTime ts) {
        return AiMessageEntity.builder()
                .id(msg.getId())
                .conversationId(convId)
                .role(msg.getRole())
                .content(msg.getContent() != null ? msg.getContent() : "")
                .modeUsed(msg.getModeUsed())
                .provider(msg.getProvider())
                .model(msg.getModel())
                .feedback(msg.getFeedback())
                .createdAt(ts)
                .build();
    }


    @Transactional(readOnly = true)
    public UserMemoryPreferences getMemory(Long userId) {
        requireOwner(userId);
        return preferencesRepo.findById(userId).map(entity -> {
            try { return objectMapper.readValue(entity.getPreferences(), UserMemoryPreferences.class); }
            catch (Exception e) { throw new IllegalStateException("Preferencias IA invalidas", e); }
        }).orElseGet(this::defaultMemory);
    }

    @Transactional
    public UserMemoryPreferences updateMemory(Long userId, UserMemoryPreferences prefs) {
        requireOwner(userId);
        var sanitized = UserMemoryPreferences.builder().memoryEnabled(prefs.isMemoryEnabled()).proactiveEnabled(prefs.isProactiveEnabled())
                .preferredLanguage(prefs.getPreferredLanguage() == null ? "es-CO" : truncate(prefs.getPreferredLanguage(), 20))
                .responseStyle(prefs.getResponseStyle() == null ? "equilibrado" : truncate(prefs.getResponseStyle(), 40))
                .customNotes(prefs.getCustomNotes() == null ? "" : truncate(prefs.getCustomNotes(), 600)).build();
        try { preferencesRepo.save(new AiUserPreferencesEntity(userId, objectMapper.writeValueAsString(sanitized))); }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException("Preferencias IA invalidas", e); }
        return sanitized;
    }

    @Transactional
    public void clearMemory(Long userId) {
        requireOwner(userId);
        preferencesRepo.deleteById(userId);
    }

    private UserMemoryPreferences defaultMemory() {
        return UserMemoryPreferences.builder().memoryEnabled(true).proactiveEnabled(true)
                .preferredLanguage("es-CO").responseStyle("equilibrado").customNotes("").build();
    }

    private String truncate(String value, int max) {
        String clean = value.trim();
        return clean.length() <= max ? clean : clean.substring(0, max);
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiConversation {
        private String id;
        private Long userId;
        private Long projectId;
        private String title;
        private AiMode mode;
        private String summary;
        private boolean temporary;
        private List<AiMessage> messages;
        private String createdAt;
        private String updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiMessage {
        private String id;
        private String role;
        private String content;
        private String modeUsed;
        private String provider;
        private String model;
        private String feedback; // "up" | "down" | null
        private List<Map<String, Object>> proposedActions;
        private Map<String, Object> chartData;
        private String createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserMemoryPreferences {
        private boolean memoryEnabled;
        private boolean proactiveEnabled;
        private String preferredLanguage;
        private String responseStyle;
        private String customNotes;
    }
}
