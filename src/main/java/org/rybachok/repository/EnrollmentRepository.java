package org.rybachok.repository;

import org.rybachok.dto.UserResponse;
import org.rybachok.entity.Course;
import org.rybachok.entity.Enrollment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    Optional<Enrollment> findByCourse_IdAndStudent_Id(Long courseId, Long studentId);

    @Query("""
            select new org.rybachok.dto.UserResponse(student.id, student.name, student.email, student.role)
            from Enrollment enrollment join enrollment.student student
            where enrollment.course.id = :courseId
            order by student.id
            """)
    List<UserResponse> findStudentsByCourseId(@Param("courseId") Long courseId);

    @Query("""
            select distinct course
            from Enrollment enrollment join enrollment.course course
            left join fetch course.tags
            where enrollment.student.id = :studentId
            order by course.id
            """)
    List<Course> findCoursesByStudentId(@Param("studentId") Long studentId);
}
