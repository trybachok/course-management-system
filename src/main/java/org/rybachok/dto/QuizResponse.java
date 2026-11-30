package org.rybachok.dto;

import org.rybachok.entity.QuestionType;

import java.util.List;

public record QuizResponse(
        Long id, Long moduleId, String title, Integer timeLimit, List<QuestionResponse> questions
) {
    public record QuestionResponse(Long id, String text, QuestionType type, List<AnswerOptionResponse> options) {
    }

    public record AnswerOptionResponse(Long id, String text) {
    }
}
