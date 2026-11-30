package org.rybachok.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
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
