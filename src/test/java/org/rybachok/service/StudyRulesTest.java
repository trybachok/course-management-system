package org.rybachok.service;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.rybachok.dto.AttemptInput.Selection;
import org.rybachok.entity.AnswerOption;
import org.rybachok.entity.Question;
import org.rybachok.entity.QuestionType;
import org.rybachok.entity.User;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudyRulesTest {
    @ParameterizedTest
    @CsvSource({"' Student@Example.org ',student@example.org", "' I@EXAMPLE.ORG ',i@example.org"})
    void normalizesEmail(String email, String expected) {
        assertThat(User.normalizeEmail(email)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"0,true", "10,true", "-1,false", "11,false"})
    void validatesGradeBoundaries(int score, boolean accepted) {
        ThrowingCallable call = () -> AssignmentService.validateGrade(score, 10);
        if (accepted) {
            assertThatCode(call).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(call).isInstanceOf(InvalidInputException.class);
        }
    }

    @ParameterizedTest
    @CsvSource({"2030-01-01T23:59:59.999999Z,false", "2030-01-02T00:00:00Z,true"})
    void checksDeadlineAtUtcMidnight(String timestamp, boolean late) {
        Clock clock = Clock.fixed(Instant.parse(timestamp), ZoneOffset.ofHours(3));
        assertThat(AssignmentService.isPastDeadline(clock.instant(), LocalDate.of(2030, 1, 1))).isEqualTo(late);
    }

    @Test
    void scoresExactSetsRegardlessOfOrder() {
        var question = mock(Question.class);
        when(question.getId()).thenReturn(1L);
        when(question.getType()).thenReturn(QuestionType.MULTIPLE_CHOICE);
        var keys = Map.of(1L, List.of(option(10L, true), option(11L, true), option(12L, false)));

        assertThat(QuizService.scoreAnswers(List.of(question), keys, List.of(new Selection(1L, List.of(11L, 10L)))))
                .isEqualTo(1);
        assertThat(QuizService.scoreAnswers(List.of(question), keys, List.of(new Selection(1L, List.of(10L)))))
                .isZero();
        assertThat(QuizService.scoreAnswers(List.of(question), keys, List.of(new Selection(1L, List.of(10L, 11L, 12L)))))
                .isZero();
    }

    private static AnswerOption option(long id, boolean correct) {
        var option = mock(AnswerOption.class);
        when(option.getId()).thenReturn(id);
        when(option.isCorrect()).thenReturn(correct);
        return option;
    }
}
