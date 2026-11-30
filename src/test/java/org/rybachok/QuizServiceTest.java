package org.rybachok;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.rybachok.dto.QuizInput;
import org.rybachok.dto.QuizInput.AnswerOptionInput;
import org.rybachok.dto.QuizInput.QuestionInput;
import org.rybachok.dto.QuizResponse;
import org.rybachok.dto.QuizResponse.AnswerOptionResponse;
import org.rybachok.entity.AnswerOption;
import org.rybachok.entity.Category;
import org.rybachok.entity.Course;
import org.rybachok.entity.QuestionType;
import org.rybachok.entity.Quiz;
import org.rybachok.entity.QuizSubmission;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.AnswerOptionRepository;
import org.rybachok.repository.CourseModuleRepository;
import org.rybachok.repository.QuestionRepository;
import org.rybachok.repository.QuizRepository;
import org.rybachok.repository.QuizSubmissionRepository;
import org.rybachok.service.ConflictException;
import org.rybachok.service.InvalidInputException;
import org.rybachok.service.NotFoundException;
import org.rybachok.service.QuizService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:quiz-service;MODE=PostgreSQL;DATABASE_TO_UPPER=false}"
})
@ActiveProfiles("test")
@CleanDatabase
class QuizServiceTest {
    @Autowired
    private QuizService service;

    @Autowired
    private QuizRepository quizzes;

    @Autowired
    private QuestionRepository questions;

    @Autowired
    private AnswerOptionRepository options;

    @Autowired
    private CourseModuleRepository modules;

    @Autowired
    private QuizSubmissionRepository attempts;

    @Autowired
    private EntityManager entities;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private ObjectMapper json;

    @Test
    void storesAnswerKeysAndOnlyExposesPublicOptionFields() throws Exception {
        Long moduleId = createModule("read");
        QuizInput input = json.readValue("""
                {
                  "title": " Тест ",
                  "timeLimit": 8,
                  "questions": [
                    {"text": " Один ", "type": "SINGLE_CHOICE", "options": [
                      {"text": " Да ", "isCorrect": true}, {"text": "Нет", "isCorrect": false}
                    ]},
                    {"text": "Несколько", "type": "MULTIPLE_CHOICE", "options": [
                      {"text": "Первый", "isCorrect": true}, {"text": "Второй", "isCorrect": true},
                      {"text": "Третий", "isCorrect": false}
                    ]}
                  ]
                }
                """, QuizInput.class);
        var created = service.createQuiz(moduleId, input);

        assertThat(created.id()).isPositive();
        assertThat(created.moduleId()).isEqualTo(moduleId);
        assertThat(created.title()).isEqualTo("Тест");
        assertThat(created.timeLimit()).isEqualTo(8);
        assertThat(created.questions()).extracting(QuizResponse.QuestionResponse::text)
                .containsExactly("Один", "Несколько");
        assertThat(created.questions().getFirst().options()).extracting(AnswerOptionResponse::text)
                .containsExactly("Да", "Нет");
        var questionIds = created.questions().stream().map(QuizResponse.QuestionResponse::id).toList();
        assertThat(options.findByQuestion_IdInOrderByIdAsc(questionIds)).extracting(AnswerOption::isCorrect)
                .containsExactly(true, false, true, true, false);

        var read = service.getQuiz(moduleId);
        assertThat(read).isEqualTo(created);
        var serialized = json.valueToTree(read);
        for (var question : serialized.path("questions")) {
            for (var option : question.path("options")) {
                assertThat(option.size()).isEqualTo(2);
                assertThat(option.path("id").isIntegralNumber()).isTrue();
                assertThat(option.path("text").isTextual()).isTrue();
            }
        }
        assertThatThrownBy(() -> service.createQuiz(moduleId, input)).isInstanceOf(ConflictException.class);
    }

    @Test
    void replacesQuestionsAndOptionsThenDeletesTheWholeQuiz() {
        Long moduleId = createModule("replace");
        var original = service.createQuiz(moduleId, validInput());
        var oldQuestion = original.questions().getFirst();

        var updated = service.updateQuiz(moduleId, new QuizInput("Новый тест", null,
                List.of(new QuestionInput("Новый вопрос", QuestionType.MULTIPLE_CHOICE,
                        List.of(new AnswerOptionInput("Первый", true), new AnswerOptionInput("Второй", true))))));

        assertThat(updated.id()).isEqualTo(original.id());
        assertThat(updated.moduleId()).isEqualTo(moduleId);
        assertThat(updated.title()).isEqualTo("Новый тест");
        assertThat(updated.timeLimit()).isNull();
        assertThat(updated.questions().getFirst().id()).isNotEqualTo(oldQuestion.id());
        assertThat(questions.findById(oldQuestion.id())).isEmpty();
        assertThat(options.findAllById(oldQuestion.options().stream().map(AnswerOptionResponse::id).toList())).isEmpty();
        assertThat(service.getQuiz(moduleId)).isEqualTo(updated);

        service.deleteQuiz(moduleId);

        assertThat(modules.existsById(moduleId)).isTrue();
        assertThat(quizzes.findById(original.id())).isEmpty();
        assertThat(questions.findByQuiz_IdOrderByIdAsc(original.id())).isEmpty();
        assertThat(options.findAllById(updated.questions().getFirst().options().stream()
                .map(AnswerOptionResponse::id).toList())).isEmpty();
        assertThatThrownBy(() -> service.getQuiz(moduleId)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.deleteQuiz(moduleId)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void rejectsInvalidLastQuestionWithoutChangingStoredData() {
        Long moduleId = createModule("invalid");
        var valid = validInput();
        var invalid = new QuizInput("Тест", null, List.of(valid.questions().getFirst(),
                new QuestionInput("Два верных", QuestionType.SINGLE_CHOICE,
                        List.of(new AnswerOptionInput("Первый", true), new AnswerOptionInput("Второй", true)))));
        long quizCount = quizzes.count();
        long questionCount = questions.count();
        long optionCount = options.count();

        assertThatThrownBy(() -> service.createQuiz(moduleId, invalid)).isInstanceOf(InvalidInputException.class);
        assertThat(quizzes.count()).isEqualTo(quizCount);
        assertThat(questions.count()).isEqualTo(questionCount);
        assertThat(options.count()).isEqualTo(optionCount);
        assertThat(quizzes.findByModule_Id(moduleId)).isEmpty();

        var noneCorrect = new QuizInput("Тест", null,
                List.of(new QuestionInput("Ни одного верного", QuestionType.MULTIPLE_CHOICE,
                        List.of(new AnswerOptionInput("Первый", false), new AnswerOptionInput("Второй", false)))));
        assertThatThrownBy(() -> service.createQuiz(moduleId, noneCorrect)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> service.createQuiz(moduleId, new QuizInput("Тест", 0, valid.questions())))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> service.createQuiz(moduleId, new QuizInput("Тест", null, List.of())))
                .isInstanceOf(ConstraintViolationException.class);
        var oneOption = new QuestionInput("Один вариант", QuestionType.SINGLE_CHOICE,
                List.of(new AnswerOptionInput("Да", true)));
        assertThatThrownBy(() -> service.createQuiz(moduleId, new QuizInput("Тест", null, List.of(oneOption))))
                .isInstanceOf(ConstraintViolationException.class);
        var missingFlag = new QuestionInput("Флаг пропущен", QuestionType.SINGLE_CHOICE,
                List.of(new AnswerOptionInput("Да", null), new AnswerOptionInput("Нет", false)));
        assertThatThrownBy(() -> service.createQuiz(moduleId, new QuizInput("Тест", null, List.of(missingFlag))))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> service.createQuiz(Long.MAX_VALUE, valid)).isInstanceOf(NotFoundException.class);

        var created = service.createQuiz(moduleId, valid);
        assertThatThrownBy(() -> service.updateQuiz(moduleId, invalid)).isInstanceOf(InvalidInputException.class);
        assertThat(service.getQuiz(moduleId)).isEqualTo(created);
    }

    @Test
    void rejectsReplacementAndDeletionAfterFirstAttempt() {
        Long moduleId = createModule("attempt");
        var created = service.createQuiz(moduleId, validInput());
        transactions.executeWithoutResult(status -> {
            var student = new User("Студент", "quiz-student@example.org", UserRole.STUDENT);
            entities.persist(student);
            var quiz = entities.getReference(Quiz.class, created.id());
            entities.persist(new QuizSubmission(quiz, student, 1, Instant.EPOCH));
        });

        assertThatThrownBy(() -> service.updateQuiz(moduleId, validInput())).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.deleteQuiz(moduleId)).isInstanceOf(ConflictException.class);
        assertThat(service.getQuiz(moduleId)).isEqualTo(created);
        assertThat(attempts.findByQuiz_IdOrderByIdAsc(created.id())).extracting(QuizSubmission::getScore)
                .containsExactly(1);
    }

    @Test
    void concurrentCreationOnlyAllowsOneQuizPerModule() throws Exception {
        Long moduleId = createModule("race");
        var start = new CyclicBarrier(2);
        Callable<Boolean> create = () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                service.createQuiz(moduleId, validInput());
                return true;
            } catch (ConflictException exception) {
                return false;
            }
        };

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(create);
            var second = executor.submit(create);
            assertThat(new Boolean[]{first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(service.getQuiz(moduleId).questions()).hasSize(1);
    }

    private Long createModule(String suffix) {
        return transactions.execute(status -> {
            var teacher = new User("Преподаватель", "quiz-teacher-" + suffix + "@example.org", UserRole.TEACHER);
            var category = new Category("Категория тестов " + suffix);
            entities.persist(teacher);
            entities.persist(category);
            var course = new Course("Курс", null, null, null, teacher, category);
            var module = course.addModule("Модуль", 1, null);
            entities.persist(course);
            entities.flush();
            return module.getId();
        });
    }

    private static QuizInput validInput() {
        return new QuizInput("Тест", 5, List.of(new QuestionInput("Вопрос", QuestionType.SINGLE_CHOICE,
                List.of(new AnswerOptionInput("Да", true), new AnswerOptionInput("Нет", false)))));
    }
}
