package org.rybachok.dto;

import java.util.List;

public record ModuleDetail(
        Long id, String title, String description, int orderIndex, Long courseId, List<LessonResponse> lessons
) {
}
