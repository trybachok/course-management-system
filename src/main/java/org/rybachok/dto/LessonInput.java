package org.rybachok.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

public record LessonInput(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 20000) String content,
        @Pattern(regexp = "^https?://.*") @URL @Size(max = 2048) String videoUrl
) {
    public LessonInput {
        title = title == null ? null : title.trim();
        content = content == null ? null : content.trim();
        videoUrl = videoUrl == null ? null : videoUrl.trim();
    }
}
