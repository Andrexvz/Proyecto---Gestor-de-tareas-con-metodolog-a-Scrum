package com.sena.scrum.service;

import com.sena.scrum.exception.BusinessRuleException;
import com.sena.scrum.exception.ResourceNotFoundException;
import com.sena.scrum.model.dto.*;
import com.sena.scrum.model.entity.*;
import com.sena.scrum.model.enums.ImpedimentStatus;
import com.sena.scrum.model.enums.SprintStatus;
import com.sena.scrum.model.enums.TaskStatus;
import com.sena.scrum.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectAuthorizationService authorization;

    private final ProjectRepository projectRepository;
    private final SprintRepository sprintRepository;
    private final UserStoryRepository userStoryRepository;
    private final TaskRepository taskRepository;
    private final EpicRepository epicRepository;
    private final ProjectMembershipRepository membershipRepository;
    private final ImpedimentRepository impedimentRepository;
    private final TaskCommentRepository commentRepository;
    private final AuditLogRepository auditLogRepository;

    @Transactional(readOnly = true)
    public List<ProjectResponse> getAllProjects() {
        return getAllProjects(authorization.currentUser());
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> getAllProjects(User user) {
        authorization.requireActor(user);
        List<Project> list;
        if (authorization.isAdmin(authorization.currentUser())) {
            list = projectRepository.findAll();
        } else {
            Set<Long> userProjectIds = membershipRepository.findByUserId(user.getId()).stream()
                    .map(m -> m.getProject().getId())
                    .collect(Collectors.toSet());
            if (userProjectIds.isEmpty()) {
                return Collections.emptyList();
            }
            list = projectRepository.findAllById(userProjectIds).stream()
                    .filter(p -> userProjectIds.contains(p.getId()))
                    .collect(Collectors.toList());
        }
        if (list.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> projectIds = list.stream().map(Project::getId).toList();
        Map<Long, List<Sprint>> sprintsByProject = sprintRepository.findByProjectIdIn(projectIds).stream()
                .collect(Collectors.groupingBy(s -> s.getProject().getId()));
        Map<Long, List<UserStory>> storiesByProject = userStoryRepository.findByProjectIdIn(projectIds).stream()
                .collect(Collectors.groupingBy(s -> s.getProject().getId()));
        Map<Long, List<Task>> tasksByProject = taskRepository.findByProjectIdIn(projectIds).stream()
                .collect(Collectors.groupingBy(t -> t.getUserStory().getProject().getId()));
        Map<Long, List<ProjectMembership>> membershipsByProject = membershipRepository.findByProjectIdIn(projectIds).stream()
                .collect(Collectors.groupingBy(m -> m.getProject().getId()));

        return list.stream()
                .map(p -> mapToResponse(
                        p,
                        authorization.roleForProject(p.getId()),
                        sprintsByProject.getOrDefault(p.getId(), Collections.emptyList()),
                        storiesByProject.getOrDefault(p.getId(), Collections.emptyList()),
                        tasksByProject.getOrDefault(p.getId(), Collections.emptyList()),
                        membershipsByProject.getOrDefault(p.getId(), Collections.emptyList())
                ))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProjectById(Long id) {
        Project project = findEntityById(id);
        return mapToResponse(project);
    }

    @Transactional(readOnly = true)
    public ProjectWorkspaceResponse getProjectWorkspace(Long id, User user) {
        authorization.requireActor(user);
        Project project = findEntityById(id);
        String myRole = authorization.roleForProject(id);

        List<Sprint> sprints = sprintRepository.findByProjectId(id);
        List<UserStory> stories = userStoryRepository.findByProjectId(id);
        List<Task> tasks = taskRepository.findByProjectId(id);
        List<Epic> epics = epicRepository.findByProjectId(id);
        List<ProjectMembership> memberships = membershipRepository.findByProjectId(id);

        ProjectResponse projectResponse = mapToResponse(project, myRole, sprints, stories, tasks, memberships);

        Map<Long, Integer> storyCountBySprintId = new HashMap<>();
        for (UserStory st : stories) {
            if (st.getSprint() != null) {
                storyCountBySprintId.merge(st.getSprint().getId(), 1, Integer::sum);
            }
        }
        List<SprintResponse> sprintResponses = sprints.stream()
                .map(sp -> mapSprintToResponse(sp, storyCountBySprintId.getOrDefault(sp.getId(), 0)))
                .collect(Collectors.toList());

        Map<Long, List<Task>> tasksByStoryId = tasks.stream()
                .filter(t -> t.getUserStory() != null)
                .collect(Collectors.groupingBy(t -> t.getUserStory().getId()));
        List<UserStoryResponse> storyResponses = stories.stream()
                .map(st -> mapStoryToResponse(st, tasksByStoryId.getOrDefault(st.getId(), Collections.emptyList())))
                .collect(Collectors.toList());

        List<Long> taskIds = tasks.stream().map(Task::getId).toList();
        Set<Long> openImpedimentTaskIds = loadOpenImpedimentTaskIds(taskIds);
        Map<Long, Integer> commentCounts = loadCommentCounts(taskIds);
        List<TaskResponse> taskResponses = tasks.stream()
                .map(t -> mapTaskToResponse(t, myRole, openImpedimentTaskIds.contains(t.getId()), commentCounts.getOrDefault(t.getId(), 0)))
                .collect(Collectors.toList());

        List<EpicResponse> epicResponses = epics.stream().map(this::mapEpicToResponse).collect(Collectors.toList());

        List<String> closedSprintIds = sprints.stream()
                .filter(sp -> (sp.getStatus() == SprintStatus.CLOSED || sp.getStatus() == SprintStatus.COMPLETED) && sp.getClosedAt() != null)
                .map(sp -> String.valueOf(sp.getId()))
                .toList();
        Set<String> closedAuditIds = closedSprintIds.isEmpty()
                ? Collections.emptySet()
                : auditLogRepository.findExistingEntityIds("SPRINT_CLOSED", "SPRINT", closedSprintIds);

        List<SprintMetricResponse> metrics = sprints.stream().map(sp -> {
            List<UserStory> spStories = stories.stream()
                    .filter(st -> st.getSprint() != null && st.getSprint().getId().equals(sp.getId()))
                    .toList();
            List<UserStory> completed = spStories.stream()
                    .filter(st -> Boolean.TRUE.equals(st.getIsCompleted()))
                    .toList();
            int planned = spStories.stream().mapToInt(st -> st.getStoryPoints() != null ? st.getStoryPoints() : 0).sum();
            int compPoints = completed.stream().mapToInt(st -> st.getStoryPoints() != null ? st.getStoryPoints() : 0).sum();
            boolean closed = sp.getStatus() == SprintStatus.CLOSED || sp.getStatus() == SprintStatus.COMPLETED;
            boolean snapshot = closed && sp.getClosedAt() != null
                    && closedAuditIds.contains(String.valueOf(sp.getId()));
            return SprintMetricResponse.builder().historicalSnapshot(snapshot).closedAt(sp.getClosedAt())
                    .sprintId(sp.getId())
                    .sprintName(sp.getName())
                    .status(sp.getStatus())
                    .startDate(sp.getStartDate())
                    .endDate(sp.getEndDate())
                    .plannedPoints(snapshot ? Objects.requireNonNullElse(sp.getPlannedPoints(), 0) : planned)
                    .completedPoints(snapshot ? Objects.requireNonNullElse(sp.getDeliveredPoints(), 0) : compPoints)
                    .totalStories(spStories.size())
                    .completedStories(completed.size())
                    .build();
        }).collect(Collectors.toList());

        return ProjectWorkspaceResponse.builder()
                .project(projectResponse)
                .sprints(sprintResponses)
                .stories(storyResponses)
                .tasks(taskResponses)
                .metrics(metrics)
                .epics(epicResponses)
                .build();
    }

    @Transactional
    public ProjectResponse createProject(ProjectRequest request) {
        authorization.requireProjectCreation();
        String code = request.getCode().toUpperCase().trim();
        if (projectRepository.existsByCode(code)) {
            throw new BusinessRuleException("Ya existe un proyecto con el código: " + code);
        }

        Project project = Project.builder()
                .code(code)
                .name(request.getName().trim())
                .description(request.getDescription())
                .build();

        Project saved = projectRepository.save(Objects.requireNonNull(project));
        User creator = authorization.currentUser();
        if (!authorization.isAdmin(creator)) {
            membershipRepository.save(ProjectMembership.builder().project(saved).user(creator)
                    .scrumRole(com.sena.scrum.model.enums.ScrumRole.PRODUCT_OWNER).build());
        }
        return mapToResponse(saved);
    }

    @Transactional
    public ProjectResponse updateProject(Long id, ProjectRequest request) {
        authorization.requireRoles(id, com.sena.scrum.model.enums.ScrumRole.PRODUCT_OWNER);
        Project project = findEntityById(id);

        String newCode = request.getCode().toUpperCase().trim();
        if (!project.getCode().equalsIgnoreCase(newCode) && projectRepository.existsByCode(newCode)) {
            throw new BusinessRuleException("Ya existe otro proyecto con el código: " + newCode);
        }

        project.setCode(newCode);
        project.setName(request.getName().trim());
        project.setDescription(request.getDescription());

        return mapToResponse(projectRepository.save(Objects.requireNonNull(project)));
    }

    @Transactional
    public void deleteProject(Long id) {
        authorization.requireAdmin();
        Project project = findEntityById(id);
        projectRepository.delete(Objects.requireNonNull(project));
    }

    public Project findEntityById(Long id) {
        authorization.requireRead(id);
        return projectRepository.findById(Objects.requireNonNull(id))
                .orElseThrow(() -> new ResourceNotFoundException("Proyecto no encontrado con ID: " + id));
    }

    public ProjectResponse mapToResponse(Project project) {
        return mapToResponse(project, authorization.currentUser());
    }

    public ProjectResponse mapToResponse(Project project, User user) {
        String myRole = authorization.roleForProject(project.getId());
        List<Sprint> sprints = sprintRepository.findByProjectId(project.getId());
        List<UserStory> pStories = userStoryRepository.findByProjectId(project.getId());
        List<Task> projectTasks = taskRepository.findByProjectId(project.getId());
        List<ProjectMembership> memberships = membershipRepository.findByProjectId(project.getId());
        return mapToResponse(project, myRole, sprints, pStories, projectTasks, memberships);
    }

    private ProjectResponse mapToResponse(
            Project project,
            String myRole,
            List<Sprint> sprints,
            List<UserStory> pStories,
            List<Task> projectTasks,
            List<ProjectMembership> memberships
    ) {
        Sprint active = sprints.stream().filter(s -> s.getStatus() == SprintStatus.ACTIVE).findFirst().orElse(null);
        int totalStories = pStories.size();
        int completedStories = (int) pStories.stream().filter(s -> Boolean.TRUE.equals(s.getIsCompleted())).count();
        int totalPoints = pStories.stream().mapToInt(s -> s.getStoryPoints() != null ? s.getStoryPoints() : 0).sum();
        int completedPoints = pStories.stream().filter(s -> Boolean.TRUE.equals(s.getIsCompleted())).mapToInt(s -> s.getStoryPoints() != null ? s.getStoryPoints() : 0).sum();

        Map<String, Long> taskCounts = new LinkedHashMap<>();
        for (TaskStatus status : TaskStatus.values()) {
            taskCounts.put(status.name(), projectTasks.stream().filter(t -> t.getStatus() == status).count());
        }
        List<ProjectMembershipResponse> members = memberships.stream()
                .map(pm -> ProjectMembershipResponse.builder()
                        .id(pm.getId())
                        .projectId(project.getId())
                        .userId(pm.getUser().getId())
                        .userFullName(pm.getUser().getFullName())
                        .userEmail(pm.getUser().getEmail())
                        .userGlobalRole(pm.getUser().getGlobalRole())
                        .scrumRole(pm.getScrumRole())
                        .createdAt(pm.getCreatedAt())
                        .build())
                .collect(Collectors.toList());

        int activeSprintStories = active == null ? 0 : (int) pStories.stream()
                .filter(st -> st.getSprint() != null && Objects.equals(st.getSprint().getId(), active.getId()))
                .count();

        return ProjectResponse.builder()
                .id(project.getId())
                .code(project.getCode())
                .name(project.getName())
                .description(project.getDescription())
                .createdAt(project.getCreatedAt())
                .totalSprints(sprints.size())
                .totalStories(totalStories)
                .myRole(myRole)
                .activeSprint(active != null ? mapSprintToResponse(active, activeSprintStories) : null)
                .completedStories(completedStories)
                .totalPoints(totalPoints)
                .completedPoints(completedPoints)
                .taskCounts(taskCounts)
                .members(members)
                .build();
    }

    private SprintResponse mapSprintToResponse(Sprint sprint, int totalStories) {
        return SprintResponse.builder()
                .id(sprint.getId())
                .projectId(sprint.getProject().getId())
                .projectName(sprint.getProject().getName())
                .name(sprint.getName())
                .goal(sprint.getGoal())
                .startDate(sprint.getStartDate())
                .endDate(sprint.getEndDate())
                .status(sprint.getStatus())
                .closedAt(sprint.getClosedAt())
                .createdAt(sprint.getCreatedAt())
                .totalStories(totalStories)
                .build();
    }

    private UserStoryResponse mapStoryToResponse(UserStory s, List<Task> storyTasks) {
        int totalTasks = storyTasks.size();
        int completedTasks = (int) storyTasks.stream().filter(t -> t.getStatus() == TaskStatus.DONE).count();
        return UserStoryResponse.builder()
                .id(s.getId())
                .projectId(s.getProject().getId())
                .projectCode(s.getProject().getCode())
                .projectName(s.getProject().getName())
                .sprintId(s.getSprint() != null ? s.getSprint().getId() : null)
                .sprintName(s.getSprint() != null ? s.getSprint().getName() : null)
                .epicId(s.getEpic() != null ? s.getEpic().getId() : null)
                .epicName(s.getEpic() != null ? s.getEpic().getName() : null)
                .epicColorHex(s.getEpic() != null ? s.getEpic().getColorHex() : null)
                .code(s.getCode())
                .title(s.getTitle())
                .description(s.getDescription())
                .acceptanceCriteria(UserStoryService.parseCriteria(s.getAcceptanceCriteria()))
                .priority(s.getPriority())
                .storyPoints(s.getStoryPoints())
                .isCompleted(Boolean.TRUE.equals(s.getIsCompleted()))
                .createdAt(s.getCreatedAt())
                .totalTasks(totalTasks)
                .completedTasks(completedTasks)
                .build();
    }

    private EpicResponse mapEpicToResponse(Epic e) {
        return EpicResponse.builder()
                .id(e.getId())
                .projectId(e.getProject().getId())
                .name(e.getName())
                .description(e.getDescription())
                .colorHex(e.getColorHex())
                .createdAt(e.getCreatedAt())
                .build();
    }

    private Set<Long> loadOpenImpedimentTaskIds(List<Long> taskIds) {
        if (taskIds.isEmpty()) {
            return Collections.emptySet();
        }
        Set<Long> result = new HashSet<>();
        for (Object[] row : impedimentRepository.countByTaskIdsAndStatus(taskIds, ImpedimentStatus.OPEN)) {
            if (row[0] != null && ((Number) row[1]).longValue() > 0) {
                result.add(((Number) row[0]).longValue());
            }
        }
        return result;
    }

    private Map<Long, Integer> loadCommentCounts(List<Long> taskIds) {
        if (taskIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Integer> result = new HashMap<>();
        for (Object[] row : commentRepository.countByTaskIds(taskIds)) {
            if (row[0] != null) {
                result.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
            }
        }
        return result;
    }

    private TaskResponse mapTaskToResponse(Task task, String myRole, boolean hasActive, int commentsCount) {
        UserStory story = task.getUserStory();
        Sprint sprint = story != null ? story.getSprint() : null;
        Project project = story != null ? story.getProject() : null;
        User assignee = task.getAssignedTo();

        Map<String, Object> assigneeMap = assignee != null ? Map.of(
                "id", assignee.getId(),
                "fullName", assignee.getFullName(),
                "email", assignee.getEmail()
        ) : null;

        Map<String, Object> storyMap = story != null ? Map.of(
                "id", story.getId(),
                "code", story.getCode() != null ? story.getCode() : "",
                "title", story.getTitle() != null ? story.getTitle() : "",
                "priority", story.getPriority() != null ? story.getPriority().name() : "MEDIUM",
                "storyPoints", story.getStoryPoints() != null ? story.getStoryPoints() : 0,
                "isCompleted", Boolean.TRUE.equals(story.getIsCompleted())
        ) : null;

        Map<String, Object> projectMap = project != null ? Map.of(
                "id", project.getId(),
                "code", project.getCode() != null ? project.getCode() : "",
                "name", project.getName() != null ? project.getName() : "",
                "myRole", myRole
        ) : null;

        Map<String, Object> sprintMap = sprint != null ? Map.of(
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
                .hasActiveImpediment(hasActive)
                .commentsCount(commentsCount)
                .createdAt(task.getCreatedAt())
                .assignee(assigneeMap)
                .story(storyMap)
                .project(projectMap)
                .sprint(sprintMap)
                .build();
    }
}
