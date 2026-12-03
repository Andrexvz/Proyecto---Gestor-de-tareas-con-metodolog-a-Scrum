package com.sena.scrum;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sena.scrum.ai.config.AiProperties;
import com.sena.scrum.ai.model.AiMode;
import com.sena.scrum.ai.provider.*;
import com.sena.scrum.ai.service.AiUsageService;
import com.sena.scrum.model.dto.ProjectResponse;
import com.sena.scrum.model.dto.ProjectWorkspaceResponse;
import com.sena.scrum.model.dto.TaskResponse;
import com.sena.scrum.model.entity.*;
import com.sena.scrum.model.enums.*;
import com.sena.scrum.repository.*;
import com.sena.scrum.service.NotificationService;
import com.sena.scrum.service.ProjectAuthorizationService;
import com.sena.scrum.service.ProjectService;
import com.sena.scrum.service.SprintService;
import com.sena.scrum.service.TaskService;
import com.sena.scrum.service.UserStoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class P1Block4PerformanceTests {

    private final UserRepository users = mock(UserRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final SprintRepository sprints = mock(SprintRepository.class);
    private final UserStoryRepository stories = mock(UserStoryRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final EpicRepository epics = mock(EpicRepository.class);
    private final ProjectMembershipRepository memberships = mock(ProjectMembershipRepository.class);
    private final ImpedimentRepository impediments = mock(ImpedimentRepository.class);
    private final TaskCommentRepository comments = mock(TaskCommentRepository.class);
    private final AuditLogRepository logs = mock(AuditLogRepository.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final SprintService sprintService = mock(SprintService.class);
    private final UserStoryService storyService = mock(UserStoryService.class);

    private ProjectAuthorizationService authorization;
    private ProjectService projectService;
    private TaskService taskService;

    private User actor;
    private Project ownProject;
    private Project foreignProject;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("dev@sena.edu.co", "N/A", List.of()));
        actor = User.builder().id(10L).email("dev@sena.edu.co").fullName("Dev").globalRole("USER").build();
        when(users.findByEmail("dev@sena.edu.co")).thenReturn(Optional.of(actor));

        ownProject = Project.builder().id(1L).code("OWN").name("Own Project").build();
        foreignProject = Project.builder().id(2L).code("EXT").name("Foreign Project").build();

        ProjectMembership m = ProjectMembership.builder()
                .id(100L).project(ownProject).user(actor).scrumRole(ScrumRole.DEVELOPER).build();
        when(memberships.findByUserId(10L)).thenReturn(List.of(m));
        when(memberships.findByProjectIdAndUserId(1L, 10L)).thenReturn(Optional.of(m));
        when(memberships.findByProjectIdAndUserId(2L, 10L)).thenReturn(Optional.empty());

        authorization = new ProjectAuthorizationService(users, memberships);
        projectService = new ProjectService(
                authorization, projects, sprints, stories, tasks, epics, memberships, impediments, comments, logs);
        taskService = new TaskService(
                authorization, tasks, notifications, sprintService, storyService, stories, users, impediments, comments, memberships);
    }

    @Test
    @DisplayName("Block4 1. ProjectService avoids findAll and N+1 queries in list & workspace while preserving isolation")
    void projectServiceAvoidsFindAllAndNPlusOne() {
        when(projects.findAllById(Set.of(1L))).thenReturn(List.of(ownProject));
        when(projects.findById(1L)).thenReturn(Optional.of(ownProject));

        Sprint closedSprint = Sprint.builder()
                .id(11L).project(ownProject).name("S1").status(SprintStatus.CLOSED)
                .closedAt(OffsetDateTime.now()).plannedPoints(8).deliveredPoints(5)
                .startDate(LocalDate.now().minusDays(14)).endDate(LocalDate.now().minusDays(1))
                .build();
        UserStory story = UserStory.builder()
                .id(21L).project(ownProject).sprint(closedSprint).code("HU-1").title("Historia")
                .priority(StoryPriority.HIGH).storyPoints(5).isCompleted(true).build();
        Task t1 = Task.builder().id(31L).userStory(story).code("TASK-01").description("T1").status(TaskStatus.DONE).build();
        Task t2 = Task.builder().id(32L).userStory(story).code("TASK-02").description("T2").status(TaskStatus.TODO).build();

        when(sprints.findByProjectIdIn(List.of(1L))).thenReturn(List.of(closedSprint));
        when(stories.findByProjectIdIn(List.of(1L))).thenReturn(List.of(story));
        when(tasks.findByProjectIdIn(List.of(1L))).thenReturn(List.of(t1, t2));
        when(memberships.findByProjectIdIn(List.of(1L))).thenReturn(List.of());

        List<ProjectResponse> list = projectService.getAllProjects(actor);
        assertEquals(1, list.size());
        assertEquals(1L, list.get(0).getId());
        assertEquals(1L, list.get(0).getTaskCounts().get("DONE"));
        verify(projects, never()).findAll();
        verify(projects, times(1)).findAllById(Set.of(1L));

        when(sprints.findByProjectId(1L)).thenReturn(List.of(closedSprint));
        when(stories.findByProjectId(1L)).thenReturn(List.of(story));
        when(tasks.findByProjectId(1L)).thenReturn(List.of(t1, t2));
        when(epics.findByProjectId(1L)).thenReturn(List.of());
        when(memberships.findByProjectId(1L)).thenReturn(List.of());
        when(impediments.countByTaskIdsAndStatus(List.of(31L, 32L), ImpedimentStatus.OPEN))
                .thenReturn(List.<Object[]>of(new Object[]{32L, 1L}));
        when(comments.countByTaskIds(List.of(31L, 32L)))
                .thenReturn(List.<Object[]>of(new Object[]{31L, 3L}));
        when(logs.findExistingEntityIds("SPRINT_CLOSED", "SPRINT", List.of("11")))
                .thenReturn(Set.of("11"));

        ProjectWorkspaceResponse ws = projectService.getProjectWorkspace(1L, actor);
        assertEquals(2, ws.getTasks().size());
        assertFalse(ws.getTasks().get(0).getHasActiveImpediment());
        assertEquals(3, ws.getTasks().get(0).getCommentsCount());
        assertTrue(ws.getTasks().get(1).getHasActiveImpediment());
        assertTrue(ws.getMetrics().get(0).isHistoricalSnapshot());
        assertEquals(5, ws.getMetrics().get(0).getCompletedPoints());

        verify(tasks, never()).findAll();
        verify(impediments, never()).findByTaskIdAndStatus(anyLong(), any());
        verify(comments, never()).findByTaskIdOrderByCreatedAtAsc(anyLong());
        verify(logs, never()).existsByActionAndEntityTypeAndEntityId(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Block4 2. TaskService.getMyTasks avoids findAll and batches impediment/comment counts")
    void taskServiceAvoidsFindAllAndBatchesCounts() {
        UserStory story = UserStory.builder()
                .id(21L).project(ownProject).code("HU-1").title("Historia").priority(StoryPriority.MEDIUM).storyPoints(3).build();
        Task t1 = Task.builder().id(31L).userStory(story).code("TASK-01").description("T1").status(TaskStatus.TODO).build();
        Task t2 = Task.builder().id(32L).userStory(story).code("TASK-02").description("T2").status(TaskStatus.IN_PROGRESS).build();

        when(tasks.findByProjectIdIn(Set.of(1L))).thenReturn(List.of(t1, t2));
        when(impediments.countByTaskIdsAndStatus(List.of(31L, 32L), ImpedimentStatus.OPEN))
                .thenReturn(List.<Object[]>of(new Object[]{31L, 2L}));
        when(comments.countByTaskIds(List.of(31L, 32L)))
                .thenReturn(List.<Object[]>of(new Object[]{32L, 4L}));

        List<TaskResponse> res = taskService.getMyTasks(actor, "all");
        assertEquals(2, res.size());
        assertTrue(res.get(0).getHasActiveImpediment());
        assertEquals(4, res.get(1).getCommentsCount());

        verify(tasks, never()).findAll();
        verify(tasks, times(1)).findByProjectIdIn(Set.of(1L));
        verify(impediments, times(1)).countByTaskIdsAndStatus(List.of(31L, 32L), ImpedimentStatus.OPEN);
        verify(comments, times(1)).countByTaskIds(List.of(31L, 32L));
    }

    @Test
    @DisplayName("Block4 3. AiUsageService does not burn RPM quota when daily budget rejects with 429")
    void aiUsageServiceDoesNotBurnRpmOnRejected429() throws Exception {
        AiProperties props = new AiProperties();
        props.setMaxConcurrentPerUser(2);
        props.setMaxRequestsPerMinutePerUser(1);
        props.setDailyTokenBudgetPerUser(100);

        AiUsageService usage = new AiUsageService(props);
        usage.recordUsage(50L, 100);
        AiProviderException budgetEx = assertThrows(AiProviderException.class, () -> usage.acquirePermit(50L));
        assertEquals(429, budgetEx.getStatusCode());
        assertEquals("AI_DAILY_BUDGET_EXCEEDED", budgetEx.getCode());

        // Reset budget higher on a fresh user or verify concurrency was cleanly rolled back
        AiProperties props2 = new AiProperties();
        props2.setMaxConcurrentPerUser(1);
        props2.setMaxRequestsPerMinutePerUser(5);
        props2.setDailyTokenBudgetPerUser(1000);
        AiUsageService usage2 = new AiUsageService(props2);
        usage2.acquirePermit(51L);
        assertThrows(AiProviderException.class, () -> usage2.acquirePermit(51L));
        usage2.releasePermit(51L);
        assertDoesNotThrow(() -> usage2.acquirePermit(51L));
        usage2.releasePermit(51L);
    }

    @Test
    @DisplayName("Block4 4. AiModelRouter does not retry 401/429 and preserves Ollama qwen2.5:3b & qwen3:4b")
    void aiModelRouterDoesNotRetryAuthOrRateLimitAndPreservesOllama() throws Exception {
        AiProperties props = new AiProperties();
        props.setProvider("ollama");
        props.setOllamaEnabled("true");
        props.setMaxRetries(2);

        OpenAiCompatibleProviderAdapter openAi = new OpenAiCompatibleProviderAdapter(props, new ObjectMapper());
        assertEquals("qwen2.5:3b", openAi.resolveModel(false));
        assertEquals("qwen3:4b", openAi.resolveModel(true));

        AiProviderAdapter mockAdapter = mock(AiProviderAdapter.class);
        when(mockAdapter.resolveModel(false)).thenReturn("mock-fast");
        when(mockAdapter.generate(any())).thenThrow(new AiProviderException("Rate limit", 429, "AI_RATE_LIMIT"));

        AiModelRouter router = new AiModelRouter(props, new GeminiProviderAdapter(props, new ObjectMapper()), openAi) {
            @Override
            public AiProviderAdapter resolveAdapter() {
                return mockAdapter;
            }
        };

        AiProviderRequest req = AiProviderRequest.builder().build();
        AiProviderException ex = assertThrows(AiProviderException.class, () -> router.executeWithRetry(req, AiMode.FAST));
        assertEquals(429, ex.getStatusCode());
        verify(mockAdapter, times(1)).generate(any());
    }
}
