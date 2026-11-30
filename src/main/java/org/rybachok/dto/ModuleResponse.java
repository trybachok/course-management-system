package org.rybachok.dto;

import org.rybachok.entity.CourseModule;

public record ModuleResponse(Long id, String title, String description, int orderIndex, Long courseId) {
    public static ModuleResponse from(CourseModule module) {
        return new ModuleResponse(
                module.getId(), module.getTitle(), module.getDescription(), module.getOrderIndex(),
                module.getCourse().getId()
        );
    }
}
