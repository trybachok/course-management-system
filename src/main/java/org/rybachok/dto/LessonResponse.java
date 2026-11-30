package org.rybachok.dto;

import org.rybachok.entity.Lesson;

public record LessonResponse(Long id, String title, String content, String videoUrl, Long moduleId) {
    public static LessonResponse from(Lesson lesson) {
        return new LessonResponse(
                lesson.getId(), lesson.getTitle(), lesson.getContent(), lesson.getVideoUrl(),
                lesson.getModule().getId()
        );
    }
}
