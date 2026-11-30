package org.rybachok.dto;

import org.rybachok.entity.Course;
import org.rybachok.entity.Tag;

import java.time.LocalDate;
import java.util.List;

public record CourseSummary(
        Long id,
        String title,
        String description,
        Long categoryId,
        Long teacherId,
        String duration,
        LocalDate startDate,
        List<Long> tagIds
) {
    public static CourseSummary from(Course course) {
        return new CourseSummary(
                course.getId(),
                course.getTitle(),
                course.getDescription(),
                course.getCategory().getId(),
                course.getTeacher().getId(),
                course.getDuration(),
                course.getStartDate(),
                course.getTags().stream().map(Tag::getId).sorted().toList()
        );
    }
}
