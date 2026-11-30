package org.rybachok.repository;

import jakarta.persistence.LockModeType;
import org.rybachok.entity.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LessonRepository extends JpaRepository<Lesson, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select lesson from Lesson lesson where lesson.id = :id")
    Optional<Lesson> findForUpdateById(@Param("id") Long id);

    List<Lesson> findByModule_IdOrderByIdAsc(Long moduleId);

    List<Lesson> findByModule_IdInOrderByIdAsc(Collection<Long> moduleIds);

    @Query("""
            select case when count(submission) > 0 then true else false end
            from Submission submission where submission.assignment.lesson.id = :id
            """)
    boolean existsLearningHistory(@Param("id") Long id);
}
