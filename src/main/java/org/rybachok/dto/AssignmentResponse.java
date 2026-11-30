package org.rybachok.dto;

import org.rybachok.entity.Assignment;

import java.time.LocalDate;

public record AssignmentResponse(
        Long id, String title, String description, LocalDate dueDate, int maxScore, Long lessonId
) {
    public static AssignmentResponse from(Assignment assignment) {
        return new AssignmentResponse(
                assignment.getId(), assignment.getTitle(), assignment.getDescription(), assignment.getDueDate(),
                assignment.getMaxScore(), assignment.getLesson().getId()
        );
    }
}
