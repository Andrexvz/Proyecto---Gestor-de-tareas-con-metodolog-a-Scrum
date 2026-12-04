package com.sena.scrum.repository;

import com.sena.scrum.model.entity.Impediment;
import com.sena.scrum.model.enums.ImpedimentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ImpedimentRepository extends JpaRepository<Impediment, Long> {
    List<Impediment> findByTaskId(Long taskId);
    List<Impediment> findByTaskIdAndStatus(Long taskId, ImpedimentStatus status);

    @Query("SELECT i.task.id, COUNT(i) FROM Impediment i WHERE i.task.id IN :taskIds AND i.status = :status GROUP BY i.task.id")
    List<Object[]> countByTaskIdsAndStatus(@Param("taskIds") Collection<Long> taskIds, @Param("status") ImpedimentStatus status);
}
