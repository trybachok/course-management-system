package org.rybachok.dto;

import java.time.LocalDate;
import java.util.List;

public record CourseDetail(
        Long id,
        String title,
        String description,
        Long categoryId,
        Long teacherId,
        String duration,
        LocalDate startDate,
        List<Long> tagIds,
        List<ModuleDetail> modules
) {
    public CourseDetail(CourseSummary summary, List<ModuleDetail> modules) {
        this(summary.id(), summary.title(), summary.description(), summary.categoryId(), summary.teacherId(),
                summary.duration(), summary.startDate(), summary.tagIds(), modules);
    }
}
