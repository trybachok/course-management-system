package org.rybachok.repository;

import org.rybachok.entity.CourseReview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CourseReviewRepository extends JpaRepository<CourseReview, Long> {
    List<CourseReview> findByCourse_IdOrderByIdAsc(Long courseId);

    Optional<CourseReview> findByCourse_IdAndStudent_Id(Long courseId, Long studentId);
}
