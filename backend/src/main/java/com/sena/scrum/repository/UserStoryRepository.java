package com.sena.scrum.repository;

import com.sena.scrum.model.entity.UserStory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface UserStoryRepository extends JpaRepository<UserStory, Long> {
    List<UserStory> findByProjectId(Long projectId);
    List<UserStory> findByProjectIdIn(Collection<Long> projectIds);
    List<UserStory> findBySprintId(Long sprintId);
    List<UserStory> findByEpicId(Long epicId);
    List<UserStory> findByProjectIdAndSprintIsNull(Long projectId);
    long countByProjectId(Long projectId);
    boolean existsByProjectIdAndCode(Long projectId, String code);
}
