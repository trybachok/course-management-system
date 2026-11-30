package org.rybachok.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ReviewInput(
        @NotNull @Min(1) @Max(5) Integer rating,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 4000) String comment
) {
    public ReviewInput {
        comment = comment == null ? null : comment.trim();
    }
}
