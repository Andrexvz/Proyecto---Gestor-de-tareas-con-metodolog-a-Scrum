package com.sena.scrum.service;

import com.sena.scrum.exception.ResourceNotFoundException;
import com.sena.scrum.model.dto.TaskRequest;
import com.sena.scrum.model.dto.TaskResponse;
import com.sena.scrum.model.entity.Sprint;
import com.sena.scrum.model.entity.Task;
import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.entity.UserStory;
import com.sena.scrum.model.enums.ImpedimentStatus;
import com.sena.scrum.model.enums.TaskStatus;
import com.sena.scrum.model.enums.ScrumRole;
import com.sena.scrum.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TaskService {

    private final ProjectAuthorizationService authorization;

    private final TaskRepository taskRepository;
    private final NotificationService notificationService;
    private final SprintService sprintService;
    private final UserStoryService userStoryService;
    private final UserStoryRepository userStoryRepository;
    private final UserRepository userRepository;
    private final ImpedimentRepository impedimentRepository;
    private final TaskCommentRepository commentRepository;
    private final ProjectMembershipRepository membershipRepository;

    @Transactional(readOnly = true)
    public List<TaskResponse> getTasksBySprint(Long sprintId) {
        sprintService.findEntityById(sprintId);
        return mapTasksToResponses(taskRepository.findBySprintId(sprintId));
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> getTasksByStory(Long storyId) {
        userStoryService.findEntityById(storyId);
        return mapTasksToResponses(taskRepository.findByUserStoryId(storyId));
    }

    @Transactional(readOnly = true)
    public TaskResponse getTaskById(Long id) {
        Task task = findEntityById(id);
        return mapToResponse(task);
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> getMyTasks(User user, String scope) {
        authorization.requireActor(user);
        if ("all".equalsIgnoreCase(scope)) {
            if (authorization.isAdmin(authorization.currentUser())) {
                return mapTasksToResponses(taskRepository.findAll());
            }
            Set<Long> userProjectIds = membershipRepository.findByUserId(user.getId()).stream()
                    .map(m -> m.getProject().getId())
                    .collect(Collectors.toSet());
            if (userProjectIds.isEmpty()) {
                return Collections.emptyList();
            }
            return mapTasksToResponses(taskRepository.findByProjectIdIn(userProjectIds));
        }

        // Default: scope === 'me'
        List<Task> assigned = taskRepository.findByAssignedToId(user.getId()).stream()
                .filter(t -> authorization.canRead(t.getUserStory().getProject().getId()))
                .collect(Collectors.toList());
        return mapTasksToResponses(assigned);
    }

    @Transactional
    public TaskResponse createTask(TaskRequest request) {
        UserStory story = userStoryService.findEntityById(request.getUserStoryId());
        authorization.requireRoles(story.getProject().getId(), ScrumRole.SCRUM_MASTER, ScrumRole.DEVELOPER);
        User assignedTo = null;
        if (request.getAssignedToId() != null) {
            authorization.requireAssignee(story.getProject().getId(), request.getAssignedToId());
            assignedTo = userRepository.findById(Objects.requireNonNull(request.getAssignedToId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Usuario asignado no encontrado con ID: " + request.getAssignedToId()));
        }

        String code = request.getCode();
        if (code == null || code.isBlank()) {
            long count = taskRepository.countByUserStoryId(story.getId()) + 1;
            code = String.format("TASK-%02d", count);
            while (taskRepository.existsByUserStoryIdAndCode(story.getId(), code.toUpperCase().trim())) {
                count++;
                code = String.format("TASK-%02d", count);
            }
        }

        Task task = Task.builder()
                .userStory(story)
                .assignedTo(assignedTo)
                .code(code.toUpperCase().trim())
                .description(request.getDescription().trim())
                .status(request.getStatus() != null ? request.getStatus() : TaskStatus.TODO)
                .build();

        Task saved = taskRepository.save(Objects.requireNonNull(task));
        syncStoryCompletion(story.getId());
        notifyAssignment(saved, null);
        return mapToResponse(saved);
    }

    @Transactional
    public TaskResponse updateTask(Long id, TaskRequest request) {
        Task task = findEntityById(id);
        Long previousAssignee = task.getAssignedTo() == null ? null : task.getAssignedTo().getId();
        authorization.requireRoles(task.getUserStory().getProject().getId(), ScrumRole.SCRUM_MASTER, ScrumRole.DEVELOPER);

        if (request.getStatus() == TaskStatus.DONE && task.getStatus() != TaskStatus.DONE) {
            validateNoOpenImpediments(task.getId());
        }

        if (request.getUserStoryId() != null && !request.getUserStoryId().equals(task.getUserStory().getId())) {
            UserStory newStory = userStoryService.findEntityById(request.getUserStoryId());
            authorization.requireSameProject(task.getUserStory().getProject().getId(), newStory.getProject().getId());
            task.setUserStory(newStory);
        }

        if (request.isAssignedToIdSet()) {
            if (request.getAssignedToId() != null && request.getAssignedToId() > 0) {
                authorization.requireAssignee(task.getUserStory().getProject().getId(), request.getAssignedToId());
                User assignedTo = userRepository.findById(Objects.requireNonNull(request.getAssignedToId()))
                        .orElseThrow(() -> new ResourceNotFoundException("Usuario asignado no encontrado con ID: " + request.getAssignedToId()));
                task.setAssignedTo(assignedTo);
            } else {
                task.setAssignedTo(null);
            }
        }

        if (request.getCode() != null && !request.getCode().isBlank()) {
            task.setCode(request.getCode().toUpperCase().trim());
        }
        if (request.getDescription() != null) {
            task.setDescription(request.getDescription().trim());
        }
        if (request.getStatus() != null) {
            task.setStatus(request.getStatus());
        }

        Task updated = taskRepository.save(Objects.requireNonNull(task));
        syncStoryCompletion(task.getUserStory().getId());
        notifyAssignment(updated, previousAssignee);
        return mapToResponse(updated);
    }

    @Transactional
    public TaskResponse patchTask(Long id, Map<String, Object> updates) {
        Task task = findEntityById(id);
        Long previousAssignee = task.getAssignedTo() == null ? null : task.getAssignedTo().getId();
        authorization.requireRoles(task.getUserStory().getProject().getId(), ScrumRole.SCRUM_MASTER, ScrumRole.DEVELOPER);

        if (updates == null || updates.isEmpty()) {
            return mapToResponse(task);
        }

        if (updates.containsKey("status") && updates.get("status") != null) {
            String statusStr = String.valueOf(updates.get("status")).trim().toUpperCase();
            TaskStatus newStatus = TaskStatus.valueOf(statusStr);
            if (newStatus == TaskStatus.DONE && task.getStatus() != TaskStatus.DONE) {
                validateNoOpenImpediments(task.getId());
            }
            task.setStatus(newStatus);
        }

        if (updates.containsKey("assignedToId")) {
            Object rawAssignee = updates.get("assignedToId");
            if (rawAssignee != null && !String.valueOf(rawAssignee).isBlank() && !"-1".equals(String.valueOf(rawAssignee)) && !"0".equals(String.valueOf(rawAssignee))) {
                Long assigneeId = Long.valueOf(String.valueOf(rawAssignee));
                authorization.requireAssignee(task.getUserStory().getProject().getId(), assigneeId);
                User assignedTo = userRepository.findById(assigneeId)
                        .orElseThrow(() -> new ResourceNotFoundException("Usuario asignado no encontrado con ID: " + assigneeId));
                task.setAssignedTo(assignedTo);
            } else {
                task.setAssignedTo(null);
            }
        }

        if (updates.containsKey("description") && updates.get("description") != null) {
            String desc = String.valueOf(updates.get("description")).trim();
            if (!desc.isBlank()) {
                task.setDescription(desc);
            }
        }

        if (updates.containsKey("code") && updates.get("code") != null) {
            String code = String.valueOf(updates.get("code")).trim();
            if (!code.isBlank()) {
                task.setCode(code.toUpperCase());
            }
        }

        if (updates.containsKey("userStoryId") && updates.get("userStoryId") != null) {
            Long storyId = Long.valueOf(String.valueOf(updates.get("userStoryId")));
            if (!storyId.equals(task.getUserStory().getId())) {
                UserStory newStory = userStoryService.findEntityById(storyId);
                authorization.requireSameProject(task.getUserStory().getProject().getId(), newStory.getProject().getId());
            task.setUserStory(newStory);
            }
        }

        Task updated = taskRepository.save(Objects.requireNonNull(task));
        syncStoryCompletion(task.getUserStory().getId());
        notifyAssignment(updated, previousAssignee);
        return mapToResponse(updated);
    }

    @Transactional
    public TaskResponse updateKanbanStatus(Long id, TaskStatus status) {
        Task task = findEntityById(id);
        authorization.requireRoles(task.getUserStory().getProject().getId(), ScrumRole.SCRUM_MASTER, ScrumRole.DEVELOPER);

        if (status == TaskStatus.DONE && task.getStatus() != TaskStatus.DONE) {
            validateNoOpenImpediments(task.getId());
        }

        task.setStatus(status);
        Task updated = taskRepository.save(Objects.requireNonNull(task));

        // Sincronización automática de progreso con la Historia de Usuario
        syncStoryCompletion(task.getUserStory().getId());

        return mapToResponse(updated);
    }

    private void validateNoOpenImpediments(Long taskId) {
        boolean hasOpenImpediments = !impedimentRepository.findByTaskIdAndStatus(taskId, ImpedimentStatus.OPEN).isEmpty();
        if (hasOpenImpediments) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede mover a Hecho una tarea con impedimentos abiertos (RF5 / HU #9)");
        }
    }

    @Transactional
    public void deleteTask(Long id) {
        Task task = findEntityById(id);
        authorization.requireRoles(task.getUserStory().getProject().getId(), ScrumRole.SCRUM_MASTER, ScrumRole.DEVELOPER);
        Long storyId = task.getUserStory().getId();
        taskRepository.delete(Objects.requireNonNull(task));
        syncStoryCompletion(storyId);
    }

    public Task findEntityById(Long id) {
        Task task = taskRepository.findById(Objects.requireNonNull(id))
                .orElseThrow(() -> new ResourceNotFoundException("Tarea no encontrada con ID: " + id));
        authorization.requireRead(task.getUserStory().getProject().getId());
        return task;
    }

    private void syncStoryCompletion(Long storyId) {
        UserStory story = userStoryRepository.findById(Objects.requireNonNull(storyId)).orElse(null);
        if (story == null) return;

        List<Task> tasks = taskRepository.findByUserStoryId(storyId);
        if (tasks.isEmpty()) {
            return;
        }

        boolean allDone = tasks.stream().allMatch(t -> t.getStatus() == TaskStatus.DONE);
        if (!story.getIsCompleted().equals(allDone)) {
            story.setIsCompleted(allDone);
            userStoryRepository.save(Objects.requireNonNull(story));
        }
    }

    private void notifyAssignment(Task task, Long previousAssignee) {
        if (task.getAssignedTo() != null && !Objects.equals(previousAssignee, task.getAssignedTo().getId())) {
            notificationService.createNotification(task.getAssignedTo(), "Se te asignó la tarea " + task.getCode());
        }
    }

    private List<TaskResponse> mapTasksToResponses(List<Task> taskList) {
        if (taskList == null || taskList.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> taskIds = taskList.stream().map(Task::getId).filter(Objects::nonNull).toList();
        Set<Long> openImpedimentTaskIds = new HashSet<>();
        Map<Long, Integer> commentCounts = new HashMap<>();
        if (!taskIds.isEmpty()) {
            for (Object[] row : impedimentRepository.countByTaskIdsAndStatus(taskIds, ImpedimentStatus.OPEN)) {
                if (row[0] != null && ((Number) row[1]).longValue() > 0) {
                    openImpedimentTaskIds.add(((Number) row[0]).longValue());
                }
            }
            for (Object[] row : commentRepository.countByTaskIds(taskIds)) {
                if (row[0] != null) {
                    commentCounts.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
                }
            }
        }
        Map<Long, String> roleCache = new HashMap<>();
        return taskList.stream().map(task -> {
            com.sena.scrum.model.entity.Project project = task.getUserStory() != null ? task.getUserStory().getProject() : null;
            String myRole = project != null
                    ? roleCache.computeIfAbsent(project.getId(), authorization::roleForProject)
                    : null;
            return mapToResponse(
                    task,
                    myRole,
                    openImpedimentTaskIds.contains(task.getId()),
                    commentCounts.getOrDefault(task.getId(), 0)
            );
        }).collect(Collectors.toList());
    }

    private TaskResponse mapToResponse(Task task) {
        com.sena.scrum.model.entity.Project project = task.getUserStory() != null ? task.getUserStory().getProject() : null;
        String myRole = project != null ? authorization.roleForProject(project.getId()) : null;
        boolean hasActiveImpediment = !impedimentRepository.findByTaskIdAndStatus(task.getId(), ImpedimentStatus.OPEN).isEmpty();
        int commentsCount = commentRepository.findByTaskIdOrderByCreatedAtAsc(task.getId()).size();
        return mapToResponse(task, myRole, hasActiveImpediment, commentsCount);
    }

    private TaskResponse mapToResponse(Task task, String myRole, boolean hasActiveImpediment, int commentsCount) {
        UserStory story = task.getUserStory();
        Sprint sprint = story != null ? story.getSprint() : null;
        com.sena.scrum.model.entity.Project project = story != null ? story.getProject() : null;
        User assignee = task.getAssignedTo();

        java.util.Map<String, Object> assigneeMap = assignee != null ? java.util.Map.of(
                "id", assignee.getId(),
                "fullName", assignee.getFullName(),
                "email", assignee.getEmail()
        ) : null;

        java.util.Map<String, Object> storyMap = story != null ? java.util.Map.of(
                "id", story.getId(),
                "code", story.getCode() != null ? story.getCode() : "",
                "title", story.getTitle() != null ? story.getTitle() : "",
                "priority", story.getPriority() != null ? story.getPriority().name() : "MEDIUM",
                "storyPoints", story.getStoryPoints() != null ? story.getStoryPoints() : 0,
                "isCompleted", Boolean.TRUE.equals(story.getIsCompleted())
        ) : null;

        java.util.Map<String, Object> projectMap = project != null ? java.util.Map.of(
                "id", project.getId(),
                "code", project.getCode() != null ? project.getCode() : "",
                "name", project.getName() != null ? project.getName() : "",
                "myRole", myRole
        ) : null;

        java.util.Map<String, Object> sprintMap = sprint != null ? java.util.Map.of(
                "id", sprint.getId(),
                "name", sprint.getName() != null ? sprint.getName() : "",
                "status", sprint.getStatus() != null ? sprint.getStatus().name() : "PLANNED",
                "startDate", sprint.getStartDate() != null ? sprint.getStartDate().toString() : "",
                "endDate", sprint.getEndDate() != null ? sprint.getEndDate().toString() : ""
        ) : null;

        return TaskResponse.builder()
                .id(task.getId())
                .userStoryId(story != null ? story.getId() : null)
                .userStoryCode(story != null ? story.getCode() : null)
                .userStoryTitle(story != null ? story.getTitle() : null)
                .sprintId(sprint != null ? sprint.getId() : null)
                .sprintName(sprint != null ? sprint.getName() : null)
                .assignedToId(assignee != null ? assignee.getId() : null)
                .assignedToName(assignee != null ? assignee.getFullName() : null)
                .assignedToEmail(assignee != null ? assignee.getEmail() : null)
                .code(task.getCode())
                .description(task.getDescription())
                .status(task.getStatus())
                .hasActiveImpediment(hasActiveImpediment)
                .commentsCount(commentsCount)
                .createdAt(task.getCreatedAt())
                .assignee(assigneeMap)
                .story(storyMap)
                .project(projectMap)
                .sprint(sprintMap)
                .build();
    }
}
