package com.sena.scrum.repository;

import com.sena.scrum.model.entity.RevokedJwtToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.OffsetDateTime;

public interface RevokedJwtTokenRepository extends JpaRepository<RevokedJwtToken, String> {
    @Modifying
    @Query(value = "INSERT INTO revoked_jwt_tokens(token_id, expires_at) VALUES (:id, :expires) ON CONFLICT (token_id) DO NOTHING", nativeQuery = true)
    int revoke(@Param("id") String tokenId, @Param("expires") OffsetDateTime expiresAt);
}
