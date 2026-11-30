package org.rybachok.repository;

import jakarta.persistence.LockModeType;
import org.rybachok.dto.CourseSummary;
import org.rybachok.entity.Course;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface CourseRepository extends JpaRepository<Course, Long> {
    boolean existsByCategory_Id(Long categoryId);

    boolean existsByTags_Id(Long tagId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select course from Course course where course.id = :id")
    Optional<Course> findForUpdateById(@Param("id") Long id);

    @Query("""
            select case when count(course) > 0 then true else false end
            from Course course
            where course.id = :id and (
                exists (select 1 from Enrollment enrollment where enrollment.course.id = course.id)
                or exists (select 1 from CourseReview review where review.course.id = course.id)
                or exists (select 1 from Submission submission
                           where submission.assignment.lesson.module.course.id = course.id)
                or exists (select 1 from QuizSubmission attempt where attempt.quiz.module.course.id = course.id)
            )
            """)
    boolean existsLearningHistory(@Param("id") Long id);

    @EntityGraph(attributePaths = "tags")
    Optional<Course> findWithTagsById(Long id);

    @Query("""
            select course
            from Course course
            left join fetch course.tags
            where (:categoryId is null or course.category.id = :categoryId)
              and (:tagId is null or exists (
                  select matchingTag.id
                  from Course taggedCourse join taggedCourse.tags matchingTag
                  where taggedCourse.id = course.id and matchingTag.id = :tagId
              ))
            order by course.id
            """)
    List<Course> findAllWithTags(
            @Param("categoryId") Long categoryId,
            @Param("tagId") Long tagId
    );

    @Transactional(readOnly = true)
    default List<CourseSummary> findSummaries(Long categoryId, Long tagId) {
        return findAllWithTags(categoryId, tagId).stream()
                .map(CourseSummary::from)
                .toList();
    }
}
