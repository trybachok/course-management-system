package org.rybachok.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record AssignmentInput(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 4000) String description,
        @NotNull LocalDate dueDate,
        @NotNull @Positive Integer maxScore
) {
    public AssignmentInput {
        title = title == null ? null : title.trim();
        description = description == null ? null : description.trim();
    }
}
