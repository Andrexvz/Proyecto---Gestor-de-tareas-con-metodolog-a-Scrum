package com.sena.scrum;

import com.sena.scrum.model.dto.*;
import com.sena.scrum.model.entity.*;
import com.sena.scrum.model.enums.*;
import com.sena.scrum.repository.*;
import com.sena.scrum.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in: fixed isolated PostgreSQL target. Fixtures roll back; never uses the default database. */
@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:postgresql://127.0.0.1:55433/scrum_metrics_block3",
    "spring.datasource.username=metrics_test",
    "spring.datasource.password=${METRICS_TEST_PASSWORD}",
    "security.jwt.secret-key=${METRICS_TEST_JWT}",
    "app.password-reset.enabled=false"
})
@EnabledIfEnvironmentVariable(named="METRICS_ISOLATED_TEST", matches="block3")
@Transactional
class MetricsPostgresTests {
    @Autowired ProjectService service;
    @Autowired SprintService sprintService;
    @Autowired ProjectRepository projects;
    @Autowired UserRepository users;
    @Autowired ProjectMembershipRepository memberships;
    @Autowired UserStoryRepository stories;
    @Autowired SprintRepository sprints;
    @Autowired TaskRepository tasks;
    @Autowired jakarta.persistence.EntityManager em;
    User actor;
    Project own, other;
    @BeforeEach void fixture() {
        actor=users.save(User.builder().email(UUID.randomUUID()+"@metrics.test").fullName("Metrics tester")
                .passwordHash("test-only-unused").role(Role.ROLE_USER).build());
        own=projects.save(Project.builder().code("M"+UUID.randomUUID().toString().substring(0,8)).name("Metrics own").build());
        other=projects.save(Project.builder().code("X"+UUID.randomUUID().toString().substring(0,8)).name("Metrics foreign").build());
        memberships.save(ProjectMembership.builder().project(own).user(actor).scrumRole(ScrumRole.SCRUM_MASTER).build());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor,null,actor.getAuthorities()));
    }
    @AfterEach void clearSecurity() { SecurityContextHolder.clearContext(); }
    Sprint sprint(Project p) {
        return sprints.save(Sprint.builder().project(p).name("Metric sprint").startDate(LocalDate.now())
                .endDate(LocalDate.now().plusDays(7)).status(SprintStatus.ACTIVE).build());
    }
    UserStory story(Project p, Sprint sp, int points, boolean done) {
        return stories.save(UserStory.builder().project(p).sprint(sp).code("S"+UUID.randomUUID().toString().substring(0,8))
                .title("Metric story").description("Fixture").storyPoints(points).isCompleted(done).build());
    }
    void task(UserStory st, TaskStatus status) {
        tasks.save(Task.builder().userStory(st).code("T"+UUID.randomUUID().toString().substring(0,8))
                .description("Fixture").status(status).build());
    }
    @Test void countsAreExactAndForeignProjectIsExcluded() {
        Sprint sp=sprint(own);
        UserStory done=story(own,sp,5,true), pending=story(own,sp,8,false);
        task(done,TaskStatus.DONE);task(done,TaskStatus.DONE);
        task(pending,TaskStatus.TODO);task(pending,TaskStatus.IN_PROGRESS);task(pending,TaskStatus.TESTING);
        task(story(other,sprint(other),100,true),TaskStatus.DONE);
        em.flush();
        var response=service.getAllProjects(actor);
        assertEquals(1,response.size());
        var p=response.get(0);
        assertEquals(own.getId(),p.getId());
        assertEquals(13,p.getTotalPoints());assertEquals(5,p.getCompletedPoints());
        assertEquals(Map.of("TODO",1L,"IN_PROGRESS",1L,"TESTING",1L,"DONE",2L),p.getTaskCounts());
        assertEquals(5,service.getProjectWorkspace(own.getId(),actor).getTasks().size());
        assertThrows(AccessDeniedException.class,()->service.getProjectWorkspace(other.getId(),actor));
        assertThrows(AccessDeniedException.class,()->service.getProjectById(other.getId()));
    }
    @Test void emptyProjectAndSprintAndZeroPointsAreRealZeros() {
        var empty=service.getProjectById(own.getId());
        assertEquals(0,empty.getTotalPoints());
        assertTrue(empty.getTaskCounts().values().stream().allMatch(n->n==0));
        Sprint sp=sprint(own);
        var metric=service.getProjectWorkspace(own.getId(),actor).getMetrics().get(0);
        assertEquals(0,metric.getTotalStories());assertEquals(0,metric.getCompletedPoints());
        story(own,sp,0,true);em.flush();
        assertEquals(0,service.getProjectById(own.getId()).getCompletedPoints());
        assertEquals(1,service.getProjectById(own.getId()).getCompletedStories());
    }
    @Test void recordedClosureSurvivesMigrationAndLaterEstimateEdits() {
        Sprint sp=sprint(own);
        UserStory done=story(own,sp,5,true), incomplete=story(own,sp,8,false);
        em.flush();
        var closure=sprintService.closeSprint(sp.getId(),SprintCloseRequest.builder().build(),actor);
        assertEquals(5,closure.getVelocity());assertEquals(13,closure.getPlannedPoints());
        assertNull(incomplete.getSprint());
        done.setStoryPoints(21);em.flush();
        var metric=service.getProjectWorkspace(own.getId(),actor).getMetrics().get(0);
        assertTrue(metric.isHistoricalSnapshot());
        assertEquals(13,metric.getPlannedPoints());assertEquals(5,metric.getCompletedPoints());
    }
    @Test void alternateClosureRecordsSnapshotAndLegacyClosureIsNotInvented() {
        Sprint sp=sprint(own);story(own,sp,3,true);story(own,sp,8,false);em.flush();
        sprintService.updateSprintStatus(sp.getId(),SprintStatus.CLOSED);
        var metric=service.getProjectWorkspace(own.getId(),actor).getMetrics().get(0);
        assertTrue(metric.isHistoricalSnapshot());assertEquals(11,metric.getPlannedPoints());assertEquals(3,metric.getCompletedPoints());
        Sprint legacy=sprint(own);legacy.setStatus(SprintStatus.CLOSED);legacy.setClosedAt(OffsetDateTime.now());em.flush();
        assertFalse(service.getProjectWorkspace(own.getId(),actor).getMetrics().stream()
                .filter(m->m.getSprintId().equals(legacy.getId())).findFirst().orElseThrow().isHistoricalSnapshot());
    }
}