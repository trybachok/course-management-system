package org.rybachok.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.rybachok.entity.QuestionType;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record QuizResponse(
        Long id, Long moduleId, String title, Integer timeLimit, List<QuestionResponse> questions
) {
    public record QuestionResponse(Long id, String text, QuestionType type, List<AnswerOptionResponse> options) {
    }

    public record AnswerOptionResponse(Long id, String text) {
    }
}
