package com.sena.scrum.service;

import com.sena.scrum.model.dto.AuditLogResponse;
import com.sena.scrum.model.entity.AuditLog;
import com.sena.scrum.model.entity.ProjectMembership;
import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.enums.ScrumRole;
import com.sena.scrum.repository.AuditLogRepository;
import com.sena.scrum.repository.ProjectMembershipRepository;
import com.sena.scrum.repository.ProjectRepository;
import com.sena.scrum.repository.SprintRepository;
import com.sena.scrum.repository.UserStoryRepository;
import com.sena.scrum.repository.TaskRepository;
import com.sena.scrum.repository.EpicRepository;
import com.sena.scrum.repository.ImpedimentRepository;
import com.sena.scrum.repository.TaskCommentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final ProjectAuthorizationService authorization;
    private final ProjectRepository projectRepository;
    private final SprintRepository sprintRepository;
    private final UserStoryRepository storyRepository;
    private final TaskRepository taskRepository;
    private final EpicRepository epicRepository;
    private final ImpedimentRepository impedimentRepository;
    private final TaskCommentRepository commentRepository;

    private final AuditLogRepository auditLogRepository;
    private final ProjectMembershipRepository membershipRepository;

    @Transactional(readOnly = true)
    public List<AuditLogResponse> getAuditLogs(String action, int limit, User currentUser) {
        validateCanViewAuditLogs(currentUser);

        int max = limit > 0 && limit <= 500 ? limit : 100;
        PageRequest pageRequest = PageRequest.of(0, max);

        List<AuditLog> logs;
        if (action != null && !action.isBlank()) {
            String requested = action.trim();
            logs = ("TASK_COMMENT_CREATED".equals(requested) || "TASK_COMMENT_ADDED".equals(requested))
                    ? auditLogRepository.findByActionInOrderByTimestampDesc(List.of("TASK_COMMENT_CREATED", "TASK_COMMENT_ADDED"), pageRequest)
                    : auditLogRepository.findByActionOrderByTimestampDesc(requested, pageRequest);
        } else {
            logs = auditLogRepository.findAllByOrderByTimestampDesc(pageRequest);
        }

        return logs.stream().filter(this::canReadLog).map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional
    public AuditLog logEvent(User user, String action, String entityType, String entityId, String details) {
        AuditLog log = AuditLog.builder()
                .user(user)
                .userName(user != null ? user.getFullName() : "SYSTEM")
                .userEmail(user != null ? user.getEmail() : null)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .details(details)
                .timestamp(OffsetDateTime.now())
                .build();

        return auditLogRepository.save(Objects.requireNonNull(log));
    }

    private void validateCanViewAuditLogs(User user) {
        authorization.requireActor(user);
        if (authorization.isAdmin(authorization.currentUser())) return;
        List<ProjectMembership> memberships = membershipRepository.findByUserId(user.getId());
        boolean isSmInAnyProject = memberships.stream().anyMatch(m -> m.getScrumRole() == ScrumRole.SCRUM_MASTER);
        if (!isSmInAnyProject) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Acceso restringido a Administradores y Scrum Masters (RNF-06)");
        }
    }

    // Legacy audit rows have no project_id. Unknown/deleted resources fail closed for non-admins.
    private boolean canReadLog(AuditLog log) {
        User actor = authorization.currentUser();
        if (authorization.isAdmin(actor)) return true;
        Long projectId = auditProjectId(log);
        return projectId != null && membershipRepository.findByProjectIdAndUserId(projectId, actor.getId())
                .map(member -> member.getScrumRole() == ScrumRole.SCRUM_MASTER).orElse(false);
    }

    private Long auditProjectId(AuditLog log) {
        try {
            Long id = Long.valueOf(log.getEntityId());
            return switch (log.getEntityType()) {
                case "PROJECT" -> projectRepository.findById(id).map(p -> p.getId()).orElse(null);
                case "SPRINT" -> sprintRepository.findById(id).map(s -> s.getProject().getId()).orElse(null);
                case "STORY", "USER_STORY" -> storyRepository.findById(id).map(s -> s.getProject().getId()).orElse(null);
                case "TASK" -> taskRepository.findById(id).map(t -> t.getUserStory().getProject().getId()).orElse(null);
                case "EPIC" -> epicRepository.findById(id).map(e -> e.getProject().getId()).orElse(null);
                case "IMPEDIMENT" -> impedimentRepository.findById(id).map(i -> i.getTask().getUserStory().getProject().getId()).orElse(null);
                case "TASK_COMMENT" -> commentRepository.findById(id).map(c -> c.getTask().getUserStory().getProject().getId()).orElse(null);
                default -> null;
            };
        } catch (NumberFormatException | NullPointerException ex) {
            return null;
        }
    }

    public AuditLogResponse toResponse(AuditLog log) {
        return AuditLogResponse.builder()
                .id(log.getId())
                .userId(log.getUser() != null ? log.getUser().getId() : null)
                .userName(log.getUserName())
                .userEmail(log.getUserEmail())
                .action(log.getAction())
                .entityType(log.getEntityType())
                .entityId(log.getEntityId())
                .details(log.getDetails())
                .timestamp(log.getTimestamp())
                .build();
    }
}
