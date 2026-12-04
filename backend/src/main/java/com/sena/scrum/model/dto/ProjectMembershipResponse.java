package com.sena.scrum.model.dto;

import com.sena.scrum.model.enums.ScrumRole;
import lombok.*;

import java.time.OffsetDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectMembershipResponse {
    private Long id;
    private Long projectId;
    private Long userId;
    private String userFullName;
    private String userEmail;
    private String userGlobalRole;

    public java.util.Map<String, Object> getUser() {
        if (userId == null) return null;
        return java.util.Map.of("id", userId, "fullName", userFullName == null ? "" : userFullName,
                "email", userEmail == null ? "" : userEmail, "globalRole", userGlobalRole == null ? "USER" : userGlobalRole);
    }
    private ScrumRole scrumRole;
    private OffsetDateTime createdAt;
}
