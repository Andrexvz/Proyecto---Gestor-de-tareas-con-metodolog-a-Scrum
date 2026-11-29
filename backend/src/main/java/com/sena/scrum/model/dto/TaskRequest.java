package com.sena.scrum.model.dto;

import com.sena.scrum.model.enums.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TaskRequest {

    private Long userStoryId;

    private Long assignedToId;

    @Builder.Default
    private boolean assignedToIdSet = false;

    private String code;

    @NotBlank(message = "La descripción de la tarea es requerida")
    private String description;

    private TaskStatus status;

    public void setAssignedToId(Long assignedToId) {
        this.assignedToId = assignedToId;
        this.assignedToIdSet = true;
    }

    public boolean isAssignedToIdSet() {
        return assignedToIdSet || assignedToId != null;
    }
}
