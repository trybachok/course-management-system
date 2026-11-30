package org.rybachok.repository;

import jakarta.persistence.LockModeType;
import org.rybachok.entity.CourseModule;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CourseModuleRepository extends JpaRepository<CourseModule, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select module from CourseModule module where module.id = :id")
    Optional<CourseModule> findForUpdateById(@Param("id") Long id);

    @EntityGraph(attributePaths = "quiz")
    List<CourseModule> findByCourse_IdOrderByOrderIndexAsc(Long courseId);

    boolean existsByCourse_IdAndOrderIndex(Long courseId, int orderIndex);

    boolean existsByCourse_IdAndOrderIndexAndIdNot(Long courseId, int orderIndex, Long moduleId);

    @Query("""
            select case when count(module) > 0 then true else false end
            from CourseModule module
            where module.id = :id and (
                exists (select 1 from Submission submission where submission.assignment.lesson.module.id = module.id)
                or exists (select 1 from QuizSubmission attempt where attempt.quiz.module.id = module.id)
            )
            """)
    boolean existsLearningHistory(@Param("id") Long id);
}
