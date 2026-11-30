package org.rybachok.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record GradeInput(
        @NotNull @Positive Long teacherId,
        @NotNull @PositiveOrZero Integer score,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 4000) String feedback
) {
    public GradeInput {
        feedback = feedback == null ? null : feedback.trim();
    }
}
