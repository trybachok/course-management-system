package org.rybachok.repository;

import org.rybachok.dto.CourseSummary;
import org.rybachok.entity.Course;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface CourseRepository extends JpaRepository<Course, Long> {
    boolean existsByCategory_Id(Long categoryId);

    boolean existsByTags_Id(Long tagId);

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
