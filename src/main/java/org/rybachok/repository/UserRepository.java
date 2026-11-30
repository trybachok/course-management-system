package org.rybachok.repository;

import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String normalizedEmail);

    boolean existsByEmail(String normalizedEmail);

    List<User> findByName(String name);

    List<User> findByRole(UserRole role);

    @Query("""
            select case when count(user) > 0 then true else false end
            from User user
            where user.id = :userId and (
                exists (select 1 from Course course where course.teacher.id = user.id)
                or exists (select 1 from Enrollment enrollment where enrollment.student.id = user.id)
                or exists (select 1 from Submission submission where submission.student.id = user.id)
                or exists (select 1 from QuizSubmission attempt where attempt.student.id = user.id)
                or exists (select 1 from CourseReview review where review.student.id = user.id)
            )
            """)
    boolean existsRoleUsage(@Param("userId") Long userId);
}
