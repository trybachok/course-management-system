package org.rybachok.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.UniqueElements;

import java.util.List;

public record AttemptInput(
        @NotNull @Positive Long studentId,
        @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid Selection> answers
) {
    public record Selection(
            @NotNull @Positive Long questionId,
            @NotNull @Size(min = 1, max = 20) @UniqueElements List<@NotNull @Positive Long> optionIds
    ) {
    }
}
