package org.rybachok.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.UniqueElements;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record CourseInput(
        @NotBlank @Size(max = 200) String title,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 4000) String description,
        @NotNull @Positive Long categoryId,
        @NotNull @Positive Long teacherId,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 80) String duration,
        LocalDate startDate,
        @NotNull @UniqueElements List<@NotNull @Positive Long> tagIds
) {
    public CourseInput {
        title = trim(title);
        description = trim(description);
        duration = trim(duration);
        if (tagIds != null) {
            tagIds = Collections.unmodifiableList(new ArrayList<>(tagIds));
        }
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
