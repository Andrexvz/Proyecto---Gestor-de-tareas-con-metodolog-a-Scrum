package com.sena.scrum.repository;

import com.sena.scrum.model.entity.AuditLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Set;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    boolean existsByActionAndEntityTypeAndEntityId(String action, String entityType, String entityId);

    @Query("SELECT DISTINCT a.entityId FROM AuditLog a WHERE a.action = :action AND a.entityType = :entityType AND a.entityId IN :entityIds")
    Set<String> findExistingEntityIds(@Param("action") String action, @Param("entityType") String entityType, @Param("entityIds") Collection<String> entityIds);

    List<AuditLog> findByActionOrderByTimestampDesc(String action, Pageable pageable);
    List<AuditLog> findByActionInOrderByTimestampDesc(List<String> actions, Pageable pageable);
    List<AuditLog> findAllByOrderByTimestampDesc(Pageable pageable);
}
