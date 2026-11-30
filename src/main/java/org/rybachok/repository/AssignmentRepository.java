package org.rybachok.repository;

import org.rybachok.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findByLesson_IdOrderByIdAsc(Long lessonId);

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
