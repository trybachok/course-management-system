package org.rybachok.repository;

import org.rybachok.entity.Submission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
    List<Submission> findByAssignment_IdOrderByIdAsc(Long assignmentId);

    List<Submission> findByStudent_IdOrderByIdAsc(Long studentId);

    boolean existsByAssignment_IdAndStudent_Id(Long assignmentId, Long studentId);

    boolean existsByAssignment_Id(Long assignmentId);

    @Query("select submission.assignment.id from Submission submission where submission.id = :id")
    Optional<Long> findAssignmentIdById(@Param("id") Long id);

    @Query("select max(submission.score) from Submission submission where submission.assignment.id = :assignmentId")
    Optional<Integer> findMaxScoreByAssignmentId(@Param("assignmentId") Long assignmentId);
}
