package org.rybachok.service;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.rybachok.dto.AttemptInput;
import org.rybachok.dto.QuizInput;
import org.rybachok.dto.QuizResponse;
import org.rybachok.dto.QuizResponse.AnswerOptionResponse;
import org.rybachok.dto.QuizResponse.QuestionResponse;
import org.rybachok.dto.QuizSubmissionResponse;
import org.rybachok.entity.AnswerOption;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.Question;
import org.rybachok.entity.QuestionType;
import org.rybachok.entity.Quiz;
import org.rybachok.entity.QuizSubmission;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.AnswerOptionRepository;
import org.rybachok.repository.CourseModuleRepository;
import org.rybachok.repository.EnrollmentRepository;
import org.rybachok.repository.QuestionRepository;
import org.rybachok.repository.QuizRepository;
import org.rybachok.repository.QuizSubmissionRepository;
import org.rybachok.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Validated
public class QuizService {
    private static final String QUIZ_NOT_FOUND = "Тест модуля не найден";
    private static final String MODULE_HAS_QUIZ = "У модуля уже есть тест";
    private static final String QUIZ_HAS_ATTEMPTS = "По тесту уже есть сохранённые результаты";

    private final CourseModuleRepository modules;
    private final QuizRepository quizzes;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final QuizSubmissionRepository attempts;
    private final EnrollmentRepository enrollments;
    private final UserRepository users;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public QuizService(
            CourseModuleRepository modules, QuizRepository quizzes, QuestionRepository questions,
            AnswerOptionRepository options, QuizSubmissionRepository attempts, EnrollmentRepository enrollments,
            UserRepository users, TransactionTemplate transactions, Clock clock
    ) {
        this.modules = modules;
        this.quizzes = quizzes;
        this.questions = questions;
        this.options = options;
        this.attempts = attempts;
        this.enrollments = enrollments;
        this.users = users;
        this.transactions = transactions;
        this.clock = clock;
    }

    public QuizResponse createQuiz(@NotNull @Positive Long moduleId, @NotNull @Valid QuizInput input) {
        validateCorrectOptions(input);
        try {
            return transactions.execute(status -> {
                var module = modules.findForUpdateById(moduleId)
                        .orElseThrow(() -> new NotFoundException("Модуль не найден"));
                if (module.getQuiz() != null) {
                    throw new ConflictException(MODULE_HAS_QUIZ);
                }
                Quiz quiz = module.createQuiz(input.title(), input.timeLimit());
                addQuestions(quiz, input);
                return fromAggregate(quizzes.saveAndFlush(quiz));
            });
        } catch (DataIntegrityViolationException exception) {
            if (quizzes.existsByModule_Id(moduleId)) {
                throw new ConflictException(MODULE_HAS_QUIZ, exception);
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public QuizResponse getQuiz(@NotNull @Positive Long moduleId) {
        Quiz quiz = quizzes.findByModule_Id(moduleId)
                .orElseThrow(() -> new NotFoundException(QUIZ_NOT_FOUND));
        List<Question> quizQuestions = questions.findByQuiz_IdOrderByIdAsc(quiz.getId());
        if (quizQuestions.isEmpty()) {
            return toResponse(quiz, List.of());
        }

        var optionsByQuestion = loadOptionsByQuestion(quizQuestions);
        var responses = quizQuestions.stream()
                .map(question -> toResponse(question, optionsByQuestion.getOrDefault(question.getId(), List.of())))
                .toList();
        return toResponse(quiz, responses);
    }

    @Transactional
    public QuizResponse updateQuiz(@NotNull @Positive Long moduleId, @NotNull @Valid QuizInput input) {
        validateCorrectOptions(input);
        Quiz quiz = lockQuiz(moduleId);
        requireNoAttempts(quiz.getId());
        quiz.replaceDetails(input.title(), input.timeLimit());
        addQuestions(quiz, input);
        quizzes.flush();
        return fromAggregate(quiz);
    }

    public void deleteQuiz(@NotNull @Positive Long moduleId) {
        try {
            transactions.executeWithoutResult(status -> {
                Quiz quiz = lockQuiz(moduleId);
                requireNoAttempts(quiz.getId());
                quiz.getModule().removeQuiz();
            });
        } catch (DataIntegrityViolationException exception) {
            var quiz = quizzes.findByModule_Id(moduleId);
            if (quiz.isPresent() && attempts.existsByQuiz_Id(quiz.get().getId())) {
                throw new ConflictException(QUIZ_HAS_ATTEMPTS, exception);
            }
            throw exception;
        }
    }

    @Transactional
    public QuizSubmissionResponse takeQuiz(@NotNull @Positive Long quizId, @NotNull @Valid AttemptInput input) {
        var quiz = quizzes.findForUpdateById(quizId).orElseThrow(() -> new NotFoundException(QUIZ_NOT_FOUND));
        Long studentId = input.studentId();
        var student = users.findForUpdateById(studentId)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
        if (student.getRole() != UserRole.STUDENT) {
            throw new ConflictException("Пройти тест может только студент");
        }
        Long courseId = quiz.getModule().getCourse().getId();
        enrollments.findForUpdateByCourseIdAndStudentId(courseId, studentId)
                .filter(enrollment -> enrollment.getStatus() == EnrollmentStatus.ACTIVE)
                .orElseThrow(() -> new ConflictException("Для прохождения теста нужна активная запись на курс"));

        var quizQuestions = questions.findByQuiz_IdOrderByIdAsc(quizId);
        var optionsByQuestion = quizQuestions.isEmpty() ? Map.<Long, List<AnswerOption>>of()
                : loadOptionsByQuestion(quizQuestions);
        int score = scoreAnswers(quizQuestions, optionsByQuestion, input.answers());
        Instant takenAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return QuizSubmissionResponse.from(attempts.save(new QuizSubmission(quiz, student, score, takenAt)));
    }

    @Transactional(readOnly = true)
    public List<QuizSubmissionResponse> listQuizResults(@NotNull @Positive Long quizId) {
        if (!quizzes.existsById(quizId)) {
            throw new NotFoundException(QUIZ_NOT_FOUND);
        }
        return attempts.findByQuiz_IdOrderByIdAsc(quizId).stream().map(QuizSubmissionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<QuizSubmissionResponse> listStudentResults(@NotNull @Positive Long studentId) {
        if (!users.existsById(studentId)) {
            throw new NotFoundException("Пользователь не найден");
        }
        return attempts.findByStudent_IdOrderByIdAsc(studentId).stream().map(QuizSubmissionResponse::from).toList();
    }

    static int scoreAnswers(
            List<Question> quizQuestions, Map<Long, List<AnswerOption>> optionsByQuestion,
            List<AttemptInput.Selection> answers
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

    private Map<Long, List<AnswerOption>> loadOptionsByQuestion(List<Question> quizQuestions) {
        var questionIds = quizQuestions.stream().map(Question::getId).toList();
        return options.findByQuestion_IdInOrderByIdAsc(questionIds).stream()
                .collect(Collectors.groupingBy(option -> option.getQuestion().getId()));
    }

    private Quiz lockQuiz(Long moduleId) {
        return quizzes.findForUpdateByModuleId(moduleId).orElseThrow(() -> new NotFoundException(QUIZ_NOT_FOUND));
    }

    private void requireNoAttempts(Long quizId) {
        if (attempts.existsByQuiz_Id(quizId)) {
            throw new ConflictException(QUIZ_HAS_ATTEMPTS);
        }
    }

    private static void validateCorrectOptions(QuizInput input) {
        int number = 0;
        for (var question : input.questions()) {
            number++;
            long correct = question.options().stream().filter(QuizInput.AnswerOptionInput::correct).count();
            if (question.type() == QuestionType.SINGLE_CHOICE && correct != 1) {
                throw new InvalidInputException("Вопрос " + number + " должен иметь ровно один правильный вариант");
            }
            if (question.type() == QuestionType.MULTIPLE_CHOICE && correct == 0) {
                throw new InvalidInputException("Вопрос " + number + " должен иметь хотя бы один правильный вариант");
            }
        }
    }

    private static void addQuestions(Quiz quiz, QuizInput input) {
        for (var item : input.questions()) {
            var question = quiz.addQuestion(item.text(), item.type());
            for (var option : item.options()) {
                question.addOption(option.text(), option.correct());
            }
        }
    }

    private static QuizResponse fromAggregate(Quiz quiz) {
        var responses = quiz.getQuestions().stream()
                .map(question -> toResponse(question, question.getOptions()))
                .toList();
        return toResponse(quiz, responses);
    }

    private static QuizResponse toResponse(Quiz quiz, List<QuestionResponse> questions) {
        return new QuizResponse(quiz.getId(), quiz.getModule().getId(), quiz.getTitle(), quiz.getTimeLimit(), questions);
    }

    private static QuestionResponse toResponse(Question question, List<AnswerOption> options) {
        var responses = options.stream()
                .map(option -> new AnswerOptionResponse(option.getId(), option.getText()))
                .toList();
        return new QuestionResponse(question.getId(), question.getText(), question.getType(), responses);
    }
}
