package org.rybachok.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.rybachok.validation.HttpUrl;

public record LessonInput(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 20000) String content,
        @HttpUrl @Size(max = 2048) String videoUrl
) {
    public LessonInput {
        title = title == null ? null : title.trim();
        content = content == null ? null : content.trim();
        videoUrl = videoUrl == null ? null : videoUrl.trim();
    }
}
