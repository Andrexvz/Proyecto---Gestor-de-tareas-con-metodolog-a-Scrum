package com.sena.scrum.repository;

import com.sena.scrum.model.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenAndUsedFalse(String token);
    Optional<PasswordResetToken> findByToken(String token);

    @org.springframework.data.jpa.repository.Query("select t.user.id from PasswordResetToken t where t.token = :token")
    Optional<Long> findUserIdByToken(@org.springframework.data.repository.query.Param("token") String token);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select t from PasswordResetToken t where t.token = :token")
    Optional<PasswordResetToken> findByTokenForUpdate(@org.springframework.data.repository.query.Param("token") String token);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update PasswordResetToken t set t.used = true where t.user.id = :userId and t.used = false")
    int invalidateForUser(@org.springframework.data.repository.query.Param("userId") Long userId);
}
