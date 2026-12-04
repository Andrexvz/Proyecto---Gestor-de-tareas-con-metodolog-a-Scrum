package com.sena.scrum.service;

import com.sena.scrum.exception.ResourceNotFoundException;
import com.sena.scrum.model.dto.UserStoryRequest;
import com.sena.scrum.model.dto.UserStoryResponse;
import com.sena.scrum.model.entity.Project;
import com.sena.scrum.model.entity.Sprint;
import com.sena.scrum.model.entity.Task;
import com.sena.scrum.model.entity.UserStory;
import com.sena.scrum.model.enums.StoryPriority;
import com.sena.scrum.model.enums.ScrumRole;
import com.sena.scrum.model.enums.TaskStatus;
import com.sena.scrum.repository.UserStoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserStoryService {

    private final ProjectAuthorizationService authorization;

    private final UserStoryRepository userStoryRepository;
    private final ProjectService projectService;
    private final SprintService sprintService;
    private final com.sena.scrum.repository.EpicRepository epicRepository;

    @Transactional(readOnly = true)
    public List<UserStoryResponse> getStoriesByProject(Long projectId) {
        projectService.findEntityById(projectId);
        return userStoryRepository.findByProjectId(projectId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserStoryResponse> getProductBacklog(Long projectId) {
        projectService.findEntityById(projectId);
        return userStoryRepository.findByProjectIdAndSprintIsNull(projectId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserStoryResponse> getSprintBacklog(Long sprintId) {
        sprintService.findEntityById(sprintId);
        return userStoryRepository.findBySprintId(sprintId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public UserStoryResponse getStoryById(Long id) {
        UserStory story = findEntityById(id);
        return mapToResponse(story);
    }

    @Transactional
    public UserStoryResponse createStory(UserStoryRequest request) {
        authorization.requireRoles(request.getProjectId(), ScrumRole.PRODUCT_OWNER);
        Project project = projectService.findEntityById(request.getProjectId());
        Sprint sprint = null;
        if (request.getSprintId() != null) {
            sprint = sprintService.findEntityById(request.getSprintId());
            authorization.requireSameProject(project.getId(), sprint.getProject().getId());
        }
        com.sena.scrum.model.entity.Epic epic = null;
        if (request.getEpicId() != null) {
            epic = epicRepository.findById(Objects.requireNonNull(request.getEpicId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Epica no encontrada"));
            authorization.requireSameProject(project.getId(), epic.getProject().getId());
        }

        String code = request.getCode();
        if (code == null || code.isBlank()) {
            long count = userStoryRepository.countByProjectId(project.getId()) + 1;
            code = String.format("%s-%d", project.getCode(), 100 + count);
            while (userStoryRepository.existsByProjectIdAndCode(project.getId(), code.toUpperCase().trim())) {
                count++;
                code = String.format("%s-%d", project.getCode(), 100 + count);
            }
        }

        UserStory story = UserStory.builder()
                .project(project)
                .sprint(sprint)
                .epic(epic)
                .code(code.toUpperCase().trim())
                .title(request.getTitle().trim())
                .description(request.getDescription().trim())
                .acceptanceCriteria(request.getAcceptanceCriteria())
                .priority(request.getPriority() != null ? request.getPriority() : StoryPriority.MEDIUM)
                .storyPoints(request.getStoryPoints() != null ? request.getStoryPoints() : 1)
                .isCompleted(request.getIsCompleted() != null ? request.getIsCompleted() : false)
                .build();

        return mapToResponse(userStoryRepository.save(Objects.requireNonNull(story)));
    }

    @Transactional
    public UserStoryResponse updateStory(Long id, UserStoryRequest request) {
        UserStory story = findEntityById(id);
        authorization.requireRoles(story.getProject().getId(), ScrumRole.PRODUCT_OWNER, ScrumRole.SCRUM_MASTER);
        if (request.getProjectId() != null) authorization.requireSameProject(story.getProject().getId(), request.getProjectId());

        if (request.getSprintId() != null) {
            Sprint sprint = sprintService.findEntityById(request.getSprintId());
            authorization.requireSameProject(story.getProject().getId(), sprint.getProject().getId());
            story.setSprint(sprint);
        }

        if (request.isEpicIdSet() && request.getEpicId() == null) story.setEpic(null);
        if (request.getStoryPoints() != null && request.getStoryPoints() < 0) throw new com.sena.scrum.exception.BusinessRuleException("Los puntos no pueden ser negativos");
        if (request.getDescription() != null && request.getDescription().isBlank()) throw new com.sena.scrum.exception.BusinessRuleException("La descripción es requerida");
        if (request.getTitle() != null && request.getTitle().isBlank()) throw new com.sena.scrum.exception.BusinessRuleException("El título es requerido");
        if (request.getEpicId() != null) {
            com.sena.scrum.model.entity.Epic epic = epicRepository.findById(Objects.requireNonNull(request.getEpicId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Epica no encontrada"));
            authorization.requireSameProject(story.getProject().getId(), epic.getProject().getId());
            story.setEpic(epic);
        }

        if (request.getCode() != null && !request.getCode().isBlank()) {
            story.setCode(request.getCode().toUpperCase().trim());
        }
        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            story.setTitle(request.getTitle().trim());
        }
        if (request.getDescription() != null) {
            story.setDescription(request.getDescription().trim());
        }
        if (request.getAcceptanceCriteria() != null) {
            story.setAcceptanceCriteria(request.getAcceptanceCriteria());
        }
        if (request.getPriority() != null) {
            story.setPriority(request.getPriority());
        }
        if (request.getStoryPoints() != null) {
            story.setStoryPoints(request.getStoryPoints());
        }
        if (request.getIsCompleted() != null) {
            story.setIsCompleted(request.getIsCompleted());
        }

        return mapToResponse(userStoryRepository.save(Objects.requireNonNull(story)));
    }

    @Transactional
    public UserStoryResponse assignStoryToSprint(Long storyId, Long sprintId) {
        UserStory story = findEntityById(storyId);
        authorization.requireRoles(story.getProject().getId(), ScrumRole.PRODUCT_OWNER, ScrumRole.SCRUM_MASTER);
        if (sprintId != null) {
            Sprint sprint = sprintService.findEntityById(sprintId);
            authorization.requireSameProject(story.getProject().getId(), sprint.getProject().getId());
            story.setSprint(sprint);
        } else {
            story.setSprint(null); // Regresa al Product Backlog
        }
        return mapToResponse(userStoryRepository.save(Objects.requireNonNull(story)));
    }

    @Transactional
    public void deleteStory(Long id) {
        UserStory story = findEntityById(id);
        authorization.requireRoles(story.getProject().getId(), ScrumRole.PRODUCT_OWNER);
        userStoryRepository.delete(Objects.requireNonNull(story));
    }

    public UserStory findEntityById(Long id) {
        UserStory story = userStoryRepository.findById(Objects.requireNonNull(id))
                .orElseThrow(() -> new ResourceNotFoundException("Historia de usuario no encontrada con ID: " + id));
        authorization.requireRead(story.getProject().getId());
        return story;
    }

    private UserStoryResponse mapToResponse(UserStory story) {
        List<Task> tasks = story.getTasks();
        int totalTasks = tasks != null ? tasks.size() : 0;
        int completedTasks = 0;
        if (tasks != null) {
            for (Task t : tasks) {
                if (t.getStatus() == TaskStatus.DONE) {
                    completedTasks++;
                }
            }
        }

        com.sena.scrum.model.entity.Epic epic = story.getEpic();

        return UserStoryResponse.builder()
                .id(story.getId())
                .projectId(story.getProject().getId())
                .projectCode(story.getProject().getCode())
                .projectName(story.getProject().getName())
                .sprintId(story.getSprint() != null ? story.getSprint().getId() : null)
                .sprintName(story.getSprint() != null ? story.getSprint().getName() : null)
                .epicId(epic != null ? epic.getId() : null)
                .epicName(epic != null ? epic.getName() : null)
                .epicColorHex(epic != null ? epic.getColorHex() : null)
                .code(story.getCode())
                .title(story.getTitle())
                .description(story.getDescription())
                .acceptanceCriteria(parseCriteria(story.getAcceptanceCriteria()))
                .priority(story.getPriority())
                .storyPoints(story.getStoryPoints())
                .isCompleted(story.getIsCompleted())
                .createdAt(story.getCreatedAt())
                .totalTasks(totalTasks)
                .completedTasks(completedTasks)
                .build();
    }

    public static List<String> parseCriteria(String criteria) {
        if (criteria == null || criteria.isBlank()) return java.util.List.of();
        return java.util.Arrays.stream(criteria.split("\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(java.util.stream.Collectors.toList());
    }
}
