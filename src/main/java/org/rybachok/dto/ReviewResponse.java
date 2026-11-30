package org.rybachok.dto;

import org.rybachok.entity.CourseReview;

import java.time.Instant;

public record ReviewResponse(Long id, Long courseId, Long studentId, int rating, String comment, Instant createdAt) {
    public static ReviewResponse from(CourseReview review) {
        return new ReviewResponse(
                review.getId(), review.getCourse().getId(), review.getStudent().getId(),
                review.getRating(), review.getComment(), review.getCreatedAt()
        );
    }
}
