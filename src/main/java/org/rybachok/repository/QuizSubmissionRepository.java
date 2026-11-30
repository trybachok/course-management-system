package org.rybachok.repository;

import org.rybachok.entity.QuizSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizSubmissionRepository extends JpaRepository<QuizSubmission, Long> {
    List<QuizSubmission> findByQuiz_IdOrderByIdAsc(Long quizId);

    List<QuizSubmission> findByStudent_IdOrderByIdAsc(Long studentId);

    boolean existsByQuiz_Id(Long quizId);
}
