package org.rybachok.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SubmissionInput(
        @NotNull @Positive Long studentId,
        @NotBlank @Size(max = 20000) String content
) {
    public SubmissionInput {
        content = content == null ? null : content.trim();
    }
}
