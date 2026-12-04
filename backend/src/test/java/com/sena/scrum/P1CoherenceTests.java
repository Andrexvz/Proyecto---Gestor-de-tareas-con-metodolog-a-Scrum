package com.sena.scrum;
import com.sena.scrum.model.dto.*;
import com.sena.scrum.model.entity.*;
import com.sena.scrum.model.enums.*;
import com.sena.scrum.repository.*;
import com.sena.scrum.security.*;
import com.sena.scrum.service.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class P1CoherenceTests {
    final UserRepository users=mock(UserRepository.class);
    final AuthenticationManager manager=mock(AuthenticationManager.class);
    final AuditLogService audit=mock(AuditLogService.class);
    final AuthService auth=new AuthService(users,mock(PasswordResetTokenRepository.class),mock(PasswordEncoder.class),
            mock(JwtService.class),manager,mock(PasswordResetDelivery.class),audit);
    final User user=User.builder().id(7L).email("fixture@example.test").fullName("Fixture").role(Role.ROLE_USER).build();
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    @Test void successfulLoginAuditsOnlyTheAuthenticatedUserWithoutCredentials(){
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        auth.login(LoginRequest.builder().email(user.getEmail()).password("fixture-password").build());
        verify(audit).logEvent(user,"USER_LOGIN","USER","7","Inicio de sesión exitoso");
    }
    @Test void failedLoginDoesNotRecordSuccess(){
        when(manager.authenticate(any())).thenThrow(new BadCredentialsException("Invalid"));
        assertThrows(BadCredentialsException.class,()->auth.login(LoginRequest.builder().email(user.getEmail()).password("invalid").build()));
        verifyNoInteractions(audit);
    }
    @Test void publicAndAdminCreationAuditTheActorAndSubjectWithoutIssuingAnAdminSession(){
        when(users.save(any())).thenAnswer(i->{User u=i.getArgument(0);u.setId(8L);return u;});
        var request=RegisterRequest.builder().email("new@example.test").fullName("New user").password("fixture-password").role(Role.ROLE_ADMINISTRADOR).build();
        var created=auth.register(request);assertEquals("USER",created.getGlobalRole());
        verify(audit).logEvent(any(User.class),eq("USER_CREATED"),eq("USER"),eq("8"),eq("Registro público de usuario"));
        user.setRole(Role.ROLE_ADMINISTRADOR);user.setGlobalRole("ADMIN");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,null,user.getAuthorities()));
        var adminCreated=auth.createUserByAdmin(request);assertNull(adminCreated.getToken());
        verify(audit).logEvent(user,"USER_CREATED","USER","8","Alta administrativa de usuario");
    }
    @Test void sprintStartRecordsOneEventAndChecksRoleBeforeTransition(){
        var permission=mock(ProjectAuthorizationService.class);when(permission.currentUser()).thenReturn(user);
        var repo=mock(SprintRepository.class);
        var sprint=Sprint.builder().id(4L).project(Project.builder().id(1L).build()).name("Sprint").build();
        when(repo.findById(4L)).thenReturn(Optional.of(sprint));when(repo.save(any())).thenAnswer(i->i.getArgument(0));
        var service=new SprintService(permission,repo,mock(ProjectService.class),mock(UserStoryRepository.class),mock(ProjectMembershipRepository.class),audit);
        service.startSprint(4L);service.startSprint(4L);
        verify(audit,times(1)).logEvent(user,"SPRINT_STARTED","SPRINT","4","Inicio del Sprint");
        verify(permission,times(2)).requireRoles(1L,ScrumRole.SCRUM_MASTER);
        sprint.setStatus(SprintStatus.PLANNED);doThrow(new org.springframework.security.access.AccessDeniedException("Denied")).when(permission).requireRoles(1L,ScrumRole.SCRUM_MASTER);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->service.startSprint(4L));
        verifyNoMoreInteractions(audit);
    }
    @Test void commentAuditFilterIncludesBothHistoricNamesWithoutChangingRows(){
        var permission=mock(ProjectAuthorizationService.class);when(permission.isAdmin(any())).thenReturn(true);
        var repo=mock(AuditLogRepository.class);
        var legacy=AuditLog.builder().id(1L).action("TASK_COMMENT_ADDED").build();
        var current=AuditLog.builder().id(2L).action("TASK_COMMENT_CREATED").build();
        when(repo.findByActionInOrderByTimestampDesc(anyList(),any())).thenReturn(List.of(legacy,current));
        var service=new AuditLogService(permission,mock(ProjectRepository.class),mock(SprintRepository.class),mock(UserStoryRepository.class),mock(TaskRepository.class),mock(EpicRepository.class),mock(ImpedimentRepository.class),mock(TaskCommentRepository.class),repo,mock(ProjectMembershipRepository.class));
        for(String action:List.of("TASK_COMMENT_ADDED","TASK_COMMENT_CREATED")) {
            assertEquals(List.of("TASK_COMMENT_ADDED","TASK_COMMENT_CREATED"),service.getAuditLogs(action,100,user).stream().map(AuditLogResponse::getAction).toList());
        }
        verify(repo,times(2)).findByActionInOrderByTimestampDesc(eq(List.of("TASK_COMMENT_CREATED","TASK_COMMENT_ADDED")),any());
        verify(repo,never()).save(any());
    }
    @Test void serverRequiredFieldsKeepTheirExistingConstraints(){
        try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()){
            var validator=factory.getValidator();
            assertFalse(validator.validate(ProjectRequest.builder().name("Project").code("").build()).isEmpty());
            assertTrue(validator.validate(ProjectRequest.builder().name("Project").code("ABC_123-XY").build()).isEmpty());
            assertFalse(validator.validate(ImpedimentResolveRequest.builder().resolutionComment(" ").build()).isEmpty());
            assertTrue(validator.validate(ImpedimentResolveRequest.builder().resolutionComment("Resuelto").build()).isEmpty());
            assertFalse(validator.validate(ImpedimentResolveRequest.builder().resolutionComment("x".repeat(501)).build()).isEmpty());
        }
    }
    @Test void persistedTaskCommentEmitsTheBackendEventWithTheTaskResource() {
        var comments=mock(TaskCommentRepository.class);var tasks=mock(TaskRepository.class);
        var task=Task.builder().id(5L).code("TASK-5").userStory(UserStory.builder().project(Project.builder().id(1L).build()).build()).build();
        when(tasks.findById(5L)).thenReturn(Optional.of(task));
        when(comments.save(any())).thenAnswer(i->{TaskComment c=i.getArgument(0);c.setId(9L);return c;});
        var service=new TaskCommentService(mock(ProjectAuthorizationService.class),comments,tasks,mock(ProjectMembershipRepository.class),audit);
        service.createComment(5L,TaskCommentRequest.builder().content("Comentario técnico").build(),user);
        verify(audit).logEvent(eq(user),eq("TASK_COMMENT_CREATED"),eq("TASK"),eq("5"),anyString());
    }
}
