package org.rybachok.repository;

import jakarta.persistence.LockModeType;
import org.rybachok.entity.CourseReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CourseReviewRepository extends JpaRepository<CourseReview, Long> {
    List<CourseReview> findByCourse_IdOrderByIdAsc(Long courseId);

    Optional<CourseReview> findByCourse_IdAndStudent_Id(Long courseId, Long studentId);

    boolean existsByCourse_IdAndStudent_Id(Long courseId, Long studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select review from CourseReview review where review.id = :id")
    Optional<CourseReview> findForUpdateById(@Param("id") Long id);
}
