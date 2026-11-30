package org.rybachok.service;

import org.rybachok.dto.AttemptInput.Selection;
import org.rybachok.entity.AnswerOption;
import org.rybachok.entity.Question;
import org.rybachok.entity.QuestionType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class QuizScoring {
    private QuizScoring() {
    }

    static int scoreAnswers(
            List<Question> quizQuestions, Map<Long, List<AnswerOption>> optionsByQuestion,
            List<Selection> answers
    ) {
        if (answers.size() != quizQuestions.size()) {
            throw new InvalidInputException("Ответьте на каждый вопрос теста ровно один раз");
        }
        var selectedByQuestion = new HashMap<Long, Set<Long>>();
        for (var answer : answers) {
            if (selectedByQuestion.putIfAbsent(answer.questionId(), new HashSet<>(answer.optionIds())) != null) {
                throw new InvalidInputException("Один вопрос указан несколько раз");
            }
        }

        int score = 0;
        for (Question question : quizQuestions) {
            Set<Long> selected = selectedByQuestion.get(question.getId());
            if (selected == null) {
                throw new InvalidInputException("Ответы должны относиться к вопросам этого теста");
            }
            if (question.getType() == QuestionType.SINGLE_CHOICE && selected.size() != 1) {
                throw new InvalidInputException("Для вопроса с одним правильным ответом выберите один вариант");
            }

            List<AnswerOption> questionOptions = optionsByQuestion.getOrDefault(question.getId(), List.of());
            var available = questionOptions.stream().map(AnswerOption::getId).collect(Collectors.toSet());
            if (!available.containsAll(selected)) {
                throw new InvalidInputException("Выбранный вариант не принадлежит вопросу");
            }
            var correct = questionOptions.stream().filter(AnswerOption::isCorrect)
                    .map(AnswerOption::getId).collect(Collectors.toSet());
            if (correct.equals(selected)) {
                score++;
            }
        }
        return score;
    }
}
