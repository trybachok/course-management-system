package org.rybachok.repository;

import jakarta.persistence.LockModeType;
import org.rybachok.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findByLesson_IdOrderByIdAsc(Long lessonId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select assignment from Assignment assignment where assignment.id = :id")
    Optional<Assignment> findForUpdateById(@Param("id") Long id);

    @Query("select assignment.lesson.module.course.id from Assignment assignment where assignment.id = :id")
    Optional<Long> findCourseIdById(@Param("id") Long id);

    @Query("""
            select assignment
            from Enrollment enrollment
            join enrollment.course.modules module
            join module.lessons lesson
            join lesson.assignments assignment
            where enrollment.student.id = :studentId
            order by assignment.id
            """)
    List<Assignment> findByEnrolledStudentId(@Param("studentId") Long studentId);
}
