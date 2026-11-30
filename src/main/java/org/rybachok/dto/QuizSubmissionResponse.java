package org.rybachok.dto;

import org.rybachok.entity.QuizSubmission;

import java.time.Instant;

public record QuizSubmissionResponse(Long id, Long quizId, Long studentId, int score, Instant takenAt) {
    public static QuizSubmissionResponse from(QuizSubmission attempt) {
        return new QuizSubmissionResponse(
                attempt.getId(), attempt.getQuiz().getId(), attempt.getStudent().getId(),
                attempt.getScore(), attempt.getTakenAt()
        );
    }
}
