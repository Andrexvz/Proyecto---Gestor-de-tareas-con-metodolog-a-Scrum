package com.sena.scrum;

import com.sena.scrum.model.dto.ProjectResponse;
import com.sena.scrum.model.dto.ProjectWorkspaceResponse;
import com.sena.scrum.model.entity.*;
import com.sena.scrum.model.enums.*;
import com.sena.scrum.repository.*;
import com.sena.scrum.service.ProjectService;
import com.sena.scrum.service.TaskService;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:55434/scrum_block4_isolated",
        "spring.datasource.username=block4_test",
        "spring.datasource.password=${BLOCK4_TEST_PASSWORD}",
        "security.jwt.secret-key=${BLOCK4_TEST_JWT}",
        "app.password-reset.enabled=false",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@EnabledIfEnvironmentVariable(named = "BLOCK4_ISOLATED_TEST", matches = "true")
@Transactional
class P1Block4PostgresTests {

    @Autowired ProjectService projectService;
    @Autowired TaskService taskService;
    @Autowired UserRepository users;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMembershipRepository memberships;
    @Autowired SprintRepository sprints;
    @Autowired UserStoryRepository stories;
    @Autowired TaskRepository tasks;
    @Autowired ImpedimentRepository impediments;
    @Autowired TaskCommentRepository comments;
    @Autowired AuditLogRepository logs;
    @Autowired EntityManager em;

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("PostgreSQL isolated: bounded SQL queries for getAllProjects, getProjectWorkspace, getMyTasks + isolation")
    void measureSqlQueryCountsAndVerifyIsolation() {
        User actor = users.save(User.builder()
                .email(UUID.randomUUID() + "@block4.test")
                .fullName("Block4 Tester")
                .passwordHash("unused-hash")
                .role(Role.ROLE_USER)
                .build());
        User foreignUser = users.save(User.builder()
                .email(UUID.randomUUID() + "@block4.test")
                .fullName("Foreign Tester")
                .passwordHash("unused-hash")
                .role(Role.ROLE_USER)
                .build());

        Project own1 = projects.save(Project.builder().code("B4A" + UUID.randomUUID().toString().substring(0, 5)).name("Own 1").build());
        Project own2 = projects.save(Project.builder().code("B4B" + UUID.randomUUID().toString().substring(0, 5)).name("Own 2").build());
        Project foreign = projects.save(Project.builder().code("B4X" + UUID.randomUUID().toString().substring(0, 5)).name("Foreign").build());

        memberships.save(ProjectMembership.builder().project(own1).user(actor).scrumRole(ScrumRole.SCRUM_MASTER).build());
        memberships.save(ProjectMembership.builder().project(own2).user(actor).scrumRole(ScrumRole.DEVELOPER).build());
        memberships.save(ProjectMembership.builder().project(foreign).user(foreignUser).scrumRole(ScrumRole.PRODUCT_OWNER).build());

        Sprint sp1 = sprints.save(Sprint.builder().project(own1).name("S1").status(SprintStatus.CLOSED)
                .closedAt(OffsetDateTime.now()).plannedPoints(8).deliveredPoints(5)
                .startDate(LocalDate.now().minusDays(14)).endDate(LocalDate.now().minusDays(1)).build());
        logs.save(AuditLog.builder().action("SPRINT_CLOSED").entityType("SPRINT").entityId(String.valueOf(sp1.getId()))
                .user(actor).userName(actor.getFullName()).userEmail(actor.getEmail()).build());

        UserStory st1 = stories.save(UserStory.builder().project(own1).sprint(sp1).code("HU-1").title("S1")
                .description("D1").storyPoints(5).isCompleted(true).build());
        for (int i = 1; i <= 5; i++) {
            Task t = tasks.save(Task.builder().userStory(st1).assignedTo(actor).code("T-" + i)
                    .description("Task " + i).status(i <= 3 ? TaskStatus.DONE : TaskStatus.TODO).build());
            comments.save(TaskComment.builder().task(t).author(actor).authorName(actor.getFullName()).authorEmail(actor.getEmail()).content("Comment " + i).build());
            if (i == 4) {
                impediments.save(Impediment.builder().task(t).createdBy(actor).creatorName(actor.getFullName()).description("Blocked").status(ImpedimentStatus.OPEN).build());
            }
        }
        UserStory foreignStory = stories.save(UserStory.builder().project(foreign).code("HU-X").title("Foreign")
                .description("DX").storyPoints(3).isCompleted(false).build());
        tasks.save(Task.builder().userStory(foreignStory).assignedTo(foreignUser).code("TX-1")
                .description("Foreign Task").status(TaskStatus.TODO).build());

        em.flush();
        em.clear();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(actor, null, actor.getAuthorities()));

        Statistics stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);

        stats.clear();
        List<ProjectResponse> list = projectService.getAllProjects(actor);
        long listQueries = stats.getPrepareStatementCount();
        assertEquals(2, list.size());
        assertTrue(list.stream().noneMatch(p -> p.getId().equals(foreign.getId())));

        stats.clear();
        ProjectWorkspaceResponse ws = projectService.getProjectWorkspace(own1.getId(), actor);
        long wsQueries = stats.getPrepareStatementCount();
        assertEquals(5, ws.getTasks().size());
        assertEquals(1, ws.getMetrics().size());
        assertTrue(ws.getMetrics().get(0).isHistoricalSnapshot());
        assertEquals(5, ws.getMetrics().get(0).getCompletedPoints());

        stats.clear();
        var myTasks = taskService.getMyTasks(actor, "all");
        long myTasksQueries = stats.getPrepareStatementCount();
        assertEquals(5, myTasks.size());

        assertThrows(AccessDeniedException.class, () -> projectService.getProjectWorkspace(foreign.getId(), actor));

        System.out.printf("BLOCK4_PG_METRICS listQueries=%d wsQueries=%d myTasksQueries=%d%n",
                listQueries, wsQueries, myTasksQueries);
        assertTrue(listQueries <= 15, "Expected bounded list queries, got " + listQueries);
        assertTrue(wsQueries <= 15, "Expected bounded workspace queries, got " + wsQueries);
        assertTrue(myTasksQueries <= 10, "Expected bounded myTasks queries, got " + myTasksQueries);
    }
}
