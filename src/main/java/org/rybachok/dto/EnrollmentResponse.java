package org.rybachok.dto;

import org.rybachok.entity.Enrollment;
import org.rybachok.entity.EnrollmentStatus;

import java.time.LocalDate;

public record EnrollmentResponse(Long id, Long studentId, Long courseId, LocalDate enrollDate, EnrollmentStatus status) {
    public static EnrollmentResponse from(Enrollment enrollment) {
        return new EnrollmentResponse(
                enrollment.getId(), enrollment.getStudent().getId(), enrollment.getCourse().getId(),
                enrollment.getEnrollDate(), enrollment.getStatus()
        );
    }
}
