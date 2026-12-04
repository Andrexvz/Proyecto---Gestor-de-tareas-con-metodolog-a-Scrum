package com.sena.scrum;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sena.scrum.controller.AuthController;
import com.sena.scrum.controller.NotificationController;
import com.sena.scrum.model.dto.*;
import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.enums.Role;
import com.sena.scrum.service.AuthService;
import com.sena.scrum.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class P1ContractTests {
    private final ObjectMapper json = new ObjectMapper();
    @Test void loginCarriesThePersistedGlobalRole() {
        AuthService auth = mock(AuthService.class);
        when(auth.login(any())).thenReturn(AuthResponse.builder().id(7L).email("fixture@example.test")
                .fullName("Fixture").role(Role.ROLE_ADMINISTRADOR).globalRole("ADMIN").token("fixture").build());
        var body = new AuthController(auth, null).login(new LoginRequest()).getBody();
        assertEquals("ADMIN", ((Map<?,?>) body.get("user")).get("globalRole"));
    }
    @Test void adminRequestRoleDeserializesWithoutChangingPublicRegistrationPolicy() throws Exception {
        RegisterRequest request=json.readValue("{\"role\":\"ROLE_ADMINISTRADOR\"}", RegisterRequest.class);
        assertEquals(Role.ROLE_ADMINISTRADOR,request.getRole());
    }
    @Test void readNotificationReturnsTheRefreshedCollectionForReact() {
        AuthService auth=mock(AuthService.class); NotificationService notifications=mock(NotificationService.class);
        when(auth.getCurrentUser("fixture")).thenReturn(User.builder().id(7L).build());
        var item=NotificationResponse.builder().id(9L).userId(7L).readStatus(true).build();
        when(notifications.getNotificationsByUser(7L)).thenReturn(List.of(item));
        var response=new NotificationController(notifications,auth).markAsRead(Map.of("notificationId",9),
                new UsernamePasswordAuthenticationToken("fixture",null,List.of())).getBody();
        verify(notifications).markAsRead(7L,9L);
        assertEquals(List.of(item),response.get("notifications"));
    }
    @Test void membersExposeSafeNestedUserAndKeepFlatFields() {
        var member=ProjectMembershipResponse.builder().userId(7L).userFullName("Fixture").userEmail("fixture@example.test")
                .userGlobalRole("ADMIN").build();
        assertEquals(7L,member.getUser().get("id"));assertEquals("ADMIN",member.getUser().get("globalRole"));
        assertFalse(member.getUser().containsKey("passwordHash"));assertEquals("Fixture",member.getUserFullName());
    }
    @Test void omittedAndExplicitlyClearedEpicAreDifferentAndPatchHasNoDefaults() throws Exception {
        var omitted=json.readValue("{}",UserStoryRequest.class);
        var cleared=json.readValue("{\"epicId\":null}",UserStoryRequest.class);
        assertFalse(omitted.isEpicIdSet());assertTrue(cleared.isEpicIdSet());assertNull(cleared.getEpicId());
        assertNull(omitted.getPriority());assertNull(omitted.getStoryPoints());assertNull(omitted.getIsCompleted());
    }
    @Test void backlogGetsTheEpicRelationAndNullWhenUnassigned() {
        var story=UserStoryResponse.builder().projectId(1L).epicId(3L).epicName("Epic").epicColorHex("#123456").build();
        assertEquals("Epic",story.getEpic().get("name"));assertEquals(3L,story.getEpic().get("id"));
        story.setEpicId(null);assertNull(story.getEpic());
    }
    @Test void assignmentNotifiesOnceAndUnrelatedUpdatesDoNotNotifyAgain() {
        var tasks=mock(com.sena.scrum.repository.TaskRepository.class);
        var users=mock(com.sena.scrum.repository.UserRepository.class);
        var notifications=mock(NotificationService.class);
        var storyService=mock(com.sena.scrum.service.UserStoryService.class);
        var story=com.sena.scrum.model.entity.UserStory.builder().id(10L)
                .project(com.sena.scrum.model.entity.Project.builder().id(1L).build()).build();
        var assignee=User.builder().id(7L).fullName("Fixture").email("fixture@example.test").build();
        when(users.findById(7L)).thenReturn(java.util.Optional.of(assignee));
        when(storyService.findEntityById(10L)).thenReturn(story);
        when(tasks.save(any())).thenAnswer(i -> { var t=(com.sena.scrum.model.entity.Task)i.getArgument(0); t.setId(20L); return t; });
        var authorization=mock(com.sena.scrum.service.ProjectAuthorizationService.class);
        when(authorization.roleForProject(1L)).thenReturn("DEVELOPER");
        var service=new com.sena.scrum.service.TaskService(
                authorization,tasks,notifications,
                mock(com.sena.scrum.service.SprintService.class),storyService,
                mock(com.sena.scrum.repository.UserStoryRepository.class),users,
                mock(com.sena.scrum.repository.ImpedimentRepository.class),
                mock(com.sena.scrum.repository.TaskCommentRepository.class),
                mock(com.sena.scrum.repository.ProjectMembershipRepository.class));
        service.createTask(TaskRequest.builder().userStoryId(10L).assignedToId(7L).description("Assigned task").build());
        var captor=org.mockito.ArgumentCaptor.forClass(com.sena.scrum.model.entity.Task.class);
        verify(tasks).save(captor.capture());
        when(tasks.findById(20L)).thenReturn(java.util.Optional.of(captor.getValue()));
        service.patchTask(20L,Map.of("assignedToId",7L,"description","Edited"));
        service.patchTask(20L,Map.of("status","IN_PROGRESS"));
        verify(notifications,times(1)).createNotification(eq(assignee),contains("TASK-"));
        var next=User.builder().id(8L).fullName("Next").email("next@example.test").build();
        when(users.findById(8L)).thenReturn(java.util.Optional.of(next));
        service.patchTask(20L,Map.of("assignedToId",8L));
        verify(notifications).createNotification(eq(next),anyString());
        service.patchTask(20L,java.util.Collections.singletonMap("assignedToId",null));
        verifyNoMoreInteractions(notifications);
    }
    @Test void explicitEpicRemovalPreservesOmittedStoryFields() throws Exception {
        var stories=mock(com.sena.scrum.repository.UserStoryRepository.class);
        var story=com.sena.scrum.model.entity.UserStory.builder().id(10L)
                .project(com.sena.scrum.model.entity.Project.builder().id(1L).build())
                .epic(com.sena.scrum.model.entity.Epic.builder().id(2L).build())
                .title("Original").description("Description").storyPoints(8)
                .priority(com.sena.scrum.model.enums.StoryPriority.HIGH).isCompleted(true).build();
        when(stories.findById(10L)).thenReturn(java.util.Optional.of(story));
        when(stories.save(any())).thenAnswer(i -> i.getArgument(0));
        var service=new com.sena.scrum.service.UserStoryService(
                mock(com.sena.scrum.service.ProjectAuthorizationService.class),stories,
                mock(com.sena.scrum.service.ProjectService.class),mock(com.sena.scrum.service.SprintService.class),
                mock(com.sena.scrum.repository.EpicRepository.class));
        var response=service.updateStory(10L,json.readValue("{\"epicId\":null}",UserStoryRequest.class));
        assertNull(response.getEpicId());assertNull(response.getEpic());
        assertEquals(8,response.getStoryPoints());assertTrue(response.getIsCompleted());
        assertEquals(com.sena.scrum.model.enums.StoryPriority.HIGH,response.getPriority());
        assertEquals("Original",response.getTitle());
    }
}
