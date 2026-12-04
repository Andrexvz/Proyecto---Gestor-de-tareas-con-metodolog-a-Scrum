package com.sena.scrum.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "revoked_jwt_tokens")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class RevokedJwtToken {
    @Id
    @Column(name = "token_id", length = 36)
    private String tokenId;
    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;
}
