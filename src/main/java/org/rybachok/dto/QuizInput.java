package org.rybachok.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.rybachok.entity.QuestionType;

import java.util.List;

public record QuizInput(
        @NotBlank @Size(max = 200) String title,
        @Positive Integer timeLimit,
        @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid QuestionInput> questions
) {
    public QuizInput {
        title = trim(title);
    }

    public record QuestionInput(
            @NotBlank @Size(max = 2000) String text,
            @NotNull QuestionType type,
            @NotNull @Size(min = 2, max = 20) List<@NotNull @Valid AnswerOptionInput> options
    ) {
        public QuestionInput {
            text = trim(text);
        }
    }

    public record AnswerOptionInput(
            @NotBlank @Size(max = 1000) String text,
            @JsonProperty("isCorrect") @NotNull Boolean correct
    ) {
        public AnswerOptionInput {
            text = trim(text);
        }
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
