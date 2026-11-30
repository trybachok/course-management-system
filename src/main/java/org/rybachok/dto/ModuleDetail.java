package org.rybachok.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ModuleDetail(
        Long id, String title, String description, int orderIndex, Long courseId, List<LessonResponse> lessons
) {
}
