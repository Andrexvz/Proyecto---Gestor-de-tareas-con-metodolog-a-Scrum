package com.sena.scrum;

import com.sena.scrum.exception.BusinessRuleException;
import com.sena.scrum.model.dto.*;
import com.sena.scrum.model.entity.*;
import com.sena.scrum.model.enums.*;
import com.sena.scrum.repository.*;
import com.sena.scrum.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Isolated service regression tests: no database, network, or application data is modified. */
class ProjectAuthorizationTests {
    private final UserRepository users = mock(UserRepository.class);
    private final ProjectMembershipRepository memberships = mock(ProjectMembershipRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final SprintRepository sprints = mock(SprintRepository.class);
    private final UserStoryRepository stories = mock(UserStoryRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final EpicRepository epics = mock(EpicRepository.class);
    private final ImpedimentRepository impediments = mock(ImpedimentRepository.class);
    private final TaskCommentRepository comments = mock(TaskCommentRepository.class);
    private final AuditLogRepository logs = mock(AuditLogRepository.class);
    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final ProjectAuthorizationService authorization = new ProjectAuthorizationService(users, memberships);
    private final ProjectService projectService = new ProjectService(authorization, projects, sprints, stories,
            tasks, epics, memberships, impediments, comments, logs);
    private final AuditLogService auditService = new AuditLogService(authorization, projects, sprints, stories,
            tasks, epics, impediments, comments, logs, memberships);
    private final SprintService sprintService = new SprintService(authorization, sprints, projectService,
            stories, memberships, auditService);
    private final UserStoryService storyService = new UserStoryService(authorization, stories,
            projectService, sprintService, epics);
    private final TaskService taskService = new TaskService(authorization, tasks, mock(NotificationService.class), sprintService,
            storyService, stories, users, impediments, comments, memberships);
    private final EpicService epicService = new EpicService(authorization, epics, projects, stories);
    private final ProjectMembershipService membershipService = new ProjectMembershipService(authorization,
            memberships, projects, users);
    private final TaskCommentService commentService = new TaskCommentService(authorization, comments,
            tasks, memberships, auditService);
    private final ImpedimentService impedimentService = new ImpedimentService(authorization, impediments,
            tasks, memberships, auditService);
    private final NotificationService notificationService = new NotificationService(authorization, notifications);
    private final User actor = User.builder().id(7L).email("member@example.test").fullName("Member")
            .role(Role.ROLE_USER).globalRole("USER").build();
    private final Project own = Project.builder().id(1L).code("OWN").name("Own").build();
    private final Project foreign = Project.builder().id(2L).code("OTHER").name("Other").build();
    private final Sprint ownSprint = Sprint.builder().id(11L).project(own).status(SprintStatus.PLANNING).build();
    private final Sprint foreignSprint = Sprint.builder().id(22L).project(foreign).status(SprintStatus.PLANNING).build();
    private final UserStory ownStory = UserStory.builder().id(101L).project(own).sprint(ownSprint)
            .title("Own story").code("OWN-1").isCompleted(false).build();
    private final UserStory foreignStory = UserStory.builder().id(202L).project(foreign).sprint(foreignSprint)
            .title("Other story").code("OTHER-1").isCompleted(false).build();
    private final Task ownTask = Task.builder().id(1001L).userStory(ownStory).status(TaskStatus.TODO).build();
    private final Task foreignTask = Task.builder().id(2002L).userStory(foreignStory).status(TaskStatus.TODO).build();

    @BeforeEach
    void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(actor, null, actor.getAuthorities()));
        when(users.findByEmail(actor.getEmail())).thenReturn(Optional.of(actor));
        when(projects.findById(1L)).thenReturn(Optional.of(own));
        when(projects.findById(2L)).thenReturn(Optional.of(foreign));
        when(sprints.findById(11L)).thenReturn(Optional.of(ownSprint));
        when(sprints.findById(22L)).thenReturn(Optional.of(foreignSprint));
        when(stories.findById(101L)).thenReturn(Optional.of(ownStory));
        when(stories.findById(202L)).thenReturn(Optional.of(foreignStory));
        when(tasks.findById(1001L)).thenReturn(Optional.of(ownTask));
        when(tasks.findById(2002L)).thenReturn(Optional.of(foreignTask));
        member(own, ScrumRole.SCRUM_MASTER);
    }

    private ProjectMembership member(Project project, ScrumRole role) {
        ProjectMembership membership = ProjectMembership.builder().id(project.getId())
                .user(actor).project(project).scrumRole(role).build();
        when(memberships.findByProjectIdAndUserId(project.getId(), actor.getId()))
                .thenReturn(Optional.of(membership));
        return membership;
    }

    @AfterEach void clearAuthentication() { SecurityContextHolder.clearContext(); }

    @Test void unauthenticatedAndMissingUsersFailClosed() {
        SecurityContextHolder.clearContext();
        assertThrows(InsufficientAuthenticationException.class, () -> projectService.getAllProjects());
        authenticate();
        when(users.findByEmail(actor.getEmail())).thenReturn(Optional.empty());
        assertThrows(InsufficientAuthenticationException.class, () -> authorization.requireRead(1L));
    }

    @Test void aRoleInOneProjectDoesNotAuthorizeAnotherProject() {
        actor.setRole(Role.ROLE_SCRUM_MASTER);
        member(foreign, ScrumRole.DEVELOPER);
        assertDoesNotThrow(() -> authorization.requireRoles(1L, ScrumRole.SCRUM_MASTER));
        assertThrows(AccessDeniedException.class, () -> authorization.requireRoles(2L, ScrumRole.SCRUM_MASTER));
        assertThrows(AccessDeniedException.class, () -> sprintService.startSprint(22L));
        verify(sprints, never()).save(any());
    }

    @Test void membershipChangesTakeEffectWithoutIssuingANewToken() {
        authorization.requireRoles(1L, ScrumRole.SCRUM_MASTER);
        member(own, ScrumRole.DEVELOPER);
        assertThrows(AccessDeniedException.class, () -> authorization.requireRoles(1L, ScrumRole.SCRUM_MASTER));
        when(memberships.findByProjectIdAndUserId(1L, actor.getId())).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class, () -> authorization.requireRead(1L));
    }

    @Test void allProjectResourceReadsRejectNonMembers() {
        when(epics.findById(200L)).thenReturn(Optional.of(Epic.builder().id(200L).project(foreign).build()));
        assertAll(
                () -> assertThrows(AccessDeniedException.class, () -> projectService.getProjectById(2L)),
                () -> assertThrows(AccessDeniedException.class, () -> projectService.getProjectWorkspace(2L, actor)),
                () -> assertThrows(AccessDeniedException.class, () -> sprintService.getSprintsByProject(2L)),
                () -> assertThrows(AccessDeniedException.class, () -> sprintService.getSprintById(22L)),
                () -> assertThrows(AccessDeniedException.class, () -> storyService.getStoriesByProject(2L)),
                () -> assertThrows(AccessDeniedException.class, () -> storyService.getProductBacklog(2L)),
                () -> assertThrows(AccessDeniedException.class, () -> storyService.getSprintBacklog(22L)),
                () -> assertThrows(AccessDeniedException.class, () -> storyService.getStoryById(202L)),
                () -> assertThrows(AccessDeniedException.class, () -> taskService.getTasksBySprint(22L)),
                () -> assertThrows(AccessDeniedException.class, () -> taskService.getTasksByStory(202L)),
                () -> assertThrows(AccessDeniedException.class, () -> taskService.getTaskById(2002L)),
                () -> assertThrows(AccessDeniedException.class, () -> epicService.getEpicsByProject(2L)),
                () -> assertThrows(AccessDeniedException.class, () -> epicService.getEpicById(200L)),
                () -> assertThrows(AccessDeniedException.class, () -> membershipService.getMembershipsByProject(2L)),
                () -> assertThrows(AccessDeniedException.class, () -> commentService.getCommentsByTask(2002L, actor)),
                () -> assertThrows(AccessDeniedException.class, () -> impedimentService.getImpedimentsByTask(2002L)));
    }

    @Test void memberReadsAndAdministratorReadsArePreserved() {
        assertDoesNotThrow(() -> projectService.getProjectWorkspace(1L, actor));
        assertDoesNotThrow(() -> taskService.getTaskById(1001L));
        actor.setGlobalRole("ADMIN");
        assertDoesNotThrow(() -> projectService.getProjectWorkspace(2L, actor));
        assertDoesNotThrow(() -> authorization.requireRoles(2L, ScrumRole.PRODUCT_OWNER));
    }

    @Test void projectListsCannotBeExpandedWithAForgedActorRole() {
        when(projects.findAll()).thenReturn(List.of(own, foreign));
        when(projects.findAllById(java.util.Set.of(1L))).thenReturn(List.of(own));
        ProjectMembership ownMembership = member(own, ScrumRole.SCRUM_MASTER);
        when(memberships.findByUserId(actor.getId())).thenReturn(List.of(ownMembership));
        User forged = User.builder().id(actor.getId()).globalRole("ADMIN").build();
        assertEquals(List.of(1L), projectService.getAllProjects(forged).stream().map(ProjectResponse::getId).toList());
    }

    @Test void foreignResourceMutationsAreRejectedBeforeSaving() {
        assertAll(
                () -> assertThrows(AccessDeniedException.class, () -> projectService.updateProject(2L, new ProjectRequest())),
                () -> assertThrows(AccessDeniedException.class, () -> sprintService.createSprint(SprintRequest.builder().projectId(2L).build())),
                () -> assertThrows(AccessDeniedException.class, () -> storyService.createStory(UserStoryRequest.builder().projectId(2L).build())),
                () -> assertThrows(AccessDeniedException.class, () -> taskService.patchTask(2002L, Map.of("status", "DONE"))),
                () -> assertThrows(AccessDeniedException.class, () -> taskService.deleteTask(2002L)),
                () -> assertThrows(AccessDeniedException.class, () -> epicService.createEpic(2L, new EpicRequest())),
                () -> assertThrows(AccessDeniedException.class, () -> membershipService.upsertMembership(2L, new ProjectMembershipRequest())),
                () -> assertThrows(AccessDeniedException.class, () -> commentService.createComment(2002L, new TaskCommentRequest(), actor)),
                () -> assertThrows(AccessDeniedException.class, () -> impedimentService.createImpediment(2002L, new ImpedimentRequest(), actor)));
        verify(tasks, never()).save(any());
        verify(stories, never()).save(any());
        verify(memberships, never()).save(any());
    }

    @Test void developersCanUpdateOwnProjectTasksButCannotManageSprintsOrMemberships() {
        member(own, ScrumRole.DEVELOPER);
        when(tasks.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));
        assertEquals(TaskStatus.IN_PROGRESS, taskService.updateKanbanStatus(1001L, TaskStatus.IN_PROGRESS).getStatus());
        assertThrows(AccessDeniedException.class, () -> sprintService.startSprint(11L));
        assertThrows(AccessDeniedException.class, () -> membershipService.upsertMembership(1L, new ProjectMembershipRequest()));
        assertThrows(AccessDeniedException.class, () -> storyService.deleteStory(101L));
    }

    @Test void storySprintAndEpicCannotCrossProjectsEvenForAnAdministrator() {
        actor.setGlobalRole("ADMIN");
        when(epics.findById(200L)).thenReturn(Optional.of(Epic.builder().id(200L).project(foreign).build()));
        assertThrows(BusinessRuleException.class, () -> storyService.assignStoryToSprint(101L, 22L));
        assertThrows(BusinessRuleException.class, () -> storyService.updateStory(101L,
                UserStoryRequest.builder().epicId(200L).build()));
        assertThrows(BusinessRuleException.class, () -> storyService.createStory(
                UserStoryRequest.builder().projectId(1L).sprintId(22L).build()));
        assertThrows(BusinessRuleException.class, () -> storyService.createStory(
                UserStoryRequest.builder().projectId(1L).epicId(200L).build()));
        verify(stories, never()).save(any());
    }

    @Test void tasksCannotBeMovedAcrossProjectsEvenWhenActorBelongsToBoth() {
        member(foreign, ScrumRole.SCRUM_MASTER);
        assertThrows(BusinessRuleException.class, () -> taskService.patchTask(1001L, Map.of("userStoryId", 202L)));
        assertThrows(BusinessRuleException.class, () -> taskService.updateTask(1001L,
                TaskRequest.builder().userStoryId(202L).build()));
        verify(tasks, never()).save(any());
    }

    @Test void assigneesMustBelongToTheTaskProject() {
        assertThrows(BusinessRuleException.class, () -> taskService.patchTask(1001L, Map.of("assignedToId", 99L)));
        verify(tasks, never()).save(any());
    }

    @Test void removedMembersCannotReadPreviouslyAssignedTasks() {
        when(tasks.findByAssignedToId(actor.getId())).thenReturn(List.of(ownTask, foreignTask));
        assertEquals(List.of(1001L), taskService.getMyTasks(actor, "me").stream().map(TaskResponse::getId).toList());
    }

    @Test void sprintClosureCannotTransferStoriesToAnotherProject() {
        member(foreign, ScrumRole.SCRUM_MASTER);
        ownSprint.setStatus(SprintStatus.ACTIVE);
        SprintCloseRequest request = new SprintCloseRequest();
        request.setDestination("NEXT_SPRINT");
        request.setTargetSprintId(22L);
        assertThrows(BusinessRuleException.class, () -> sprintService.closeSprint(11L, request, actor));
        verify(sprints, never()).save(any());
        verify(stories, never()).save(any());
    }

    @Test void notificationOwnershipIsEnforcedAtServiceBoundary() {
        assertThrows(AccessDeniedException.class, () -> notificationService.getNotificationsByUser(99L));
        assertThrows(AccessDeniedException.class, () -> notificationService.markAsRead(99L, null));
        assertDoesNotThrow(() -> notificationService.getNotificationsByUser(actor.getId()));
        verify(notifications, never()).saveAll(any());
    }

    @Test void scrumMasterAuditAccessIsLimitedToTheirProjectAndKnownResources() {
        ProjectMembership ownMembership = member(own, ScrumRole.SCRUM_MASTER);
        when(memberships.findByUserId(actor.getId())).thenReturn(List.of(ownMembership));
        AuditLog ownLog = AuditLog.builder().id(1L).entityType("TASK").entityId("1001").build();
        AuditLog foreignLog = AuditLog.builder().id(2L).entityType("TASK").entityId("2002").build();
        AuditLog deletedLog = AuditLog.builder().id(3L).entityType("TASK").entityId("9999").build();
        AuditLog unknownLog = AuditLog.builder().id(4L).entityType("AUTH").entityId("7").build();
        when(logs.findAllByOrderByTimestampDesc(any())).thenReturn(List.of(ownLog, foreignLog, deletedLog, unknownLog));
        assertEquals(List.of(1L), auditService.getAuditLogs(null, 100, actor).stream().map(AuditLogResponse::getId).toList());
        actor.setGlobalRole("ADMIN");
        assertEquals(4, auditService.getAuditLogs(null, 100, actor).size());
    }
    @Test void serializedRolesComeFromTheRequestedProjectNotAGlobalDefault() {
        assertEquals("SCRUM_MASTER",taskService.getTaskById(1001L).getProject().get("myRole"));
        member(own,ScrumRole.PRODUCT_OWNER);
        assertEquals("PRODUCT_OWNER",projectService.getProjectWorkspace(1L,actor).getProject().getMyRole());
        assertEquals("PRODUCT_OWNER",taskService.getTaskById(1001L).getProject().get("myRole"));
        assertThrows(AccessDeniedException.class,()->authorization.roleForProject(2L));
        actor.setGlobalRole("ADMIN");
        assertEquals("ADMIN",taskService.getTaskById(2002L).getProject().get("myRole"));
    }
}
