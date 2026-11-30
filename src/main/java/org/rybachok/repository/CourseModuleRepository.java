package org.rybachok.repository;

import org.rybachok.entity.CourseModule;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseModuleRepository extends JpaRepository<CourseModule, Long> {
    @EntityGraph(attributePaths = "quiz")
    List<CourseModule> findByCourse_IdOrderByOrderIndexAsc(Long courseId);

    boolean existsByCourse_IdAndOrderIndex(Long courseId, int orderIndex);

    boolean existsByCourse_IdAndOrderIndexAndIdNot(Long courseId, int orderIndex, Long moduleId);
}
