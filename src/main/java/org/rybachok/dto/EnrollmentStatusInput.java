package org.rybachok.dto;

import jakarta.validation.constraints.NotNull;
import org.rybachok.entity.EnrollmentStatus;

public record EnrollmentStatusInput(@NotNull EnrollmentStatus status) {
}
