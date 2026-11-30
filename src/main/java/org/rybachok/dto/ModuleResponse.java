package org.rybachok.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.rybachok.entity.CourseModule;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ModuleResponse(Long id, String title, String description, int orderIndex, Long courseId) {
    public static ModuleResponse from(CourseModule module) {
        return new ModuleResponse(
                module.getId(), module.getTitle(), module.getDescription(), module.getOrderIndex(),
                module.getCourse().getId()
        );
    }
}
