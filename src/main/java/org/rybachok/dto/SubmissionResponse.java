package org.rybachok.dto;

import org.rybachok.entity.Submission;

import java.time.Instant;

public record SubmissionResponse(
        Long id, Long assignmentId, Long studentId, String content, Instant submittedAt, Integer score, String feedback
) {
    public static SubmissionResponse from(Submission submission) {
        return new SubmissionResponse(
                submission.getId(), submission.getAssignment().getId(), submission.getStudent().getId(),
                submission.getContent(), submission.getSubmittedAt(), submission.getScore(), submission.getFeedback()
        );
    }
}
