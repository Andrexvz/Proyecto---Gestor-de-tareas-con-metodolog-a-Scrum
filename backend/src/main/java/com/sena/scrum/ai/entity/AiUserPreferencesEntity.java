package com.sena.scrum.ai.entity;
import jakarta.persistence.*;
import lombok.*;
@Entity
@Table(name = "ai_user_preferences")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AiUserPreferencesEntity {
    @Id @Column(name = "user_id") private Long userId;
    @Column(nullable = false, columnDefinition = "TEXT") private String preferences;
}
