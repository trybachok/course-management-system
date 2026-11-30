package org.rybachok.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ModuleInput(
        @NotBlank @Size(max = 200) String title,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 4000) String description,
        @NotNull @Positive Integer orderIndex
) {
    public ModuleInput {
        title = title == null ? null : title.trim();
        description = description == null ? null : description.trim();
    }
}
