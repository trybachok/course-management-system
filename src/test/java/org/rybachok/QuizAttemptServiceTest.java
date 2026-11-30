package org.rybachok;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.rybachok.dto.AttemptInput;
import org.rybachok.dto.AttemptInput.Selection;
import org.rybachok.dto.QuizInput;
import org.rybachok.dto.QuizInput.AnswerOptionInput;
import org.rybachok.dto.QuizInput.QuestionInput;
import org.rybachok.dto.QuizResponse;
import org.rybachok.dto.QuizResponse.QuestionResponse;
import org.rybachok.dto.QuizSubmissionResponse;
import org.rybachok.entity.Category;
import org.rybachok.entity.Course;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.QuestionType;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.service.ConflictException;
import org.rybachok.service.EnrollmentService;
import org.rybachok.service.InvalidInputException;
import org.rybachok.service.NotFoundException;
import org.rybachok.service.QuizService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:quiz-attempts;MODE=PostgreSQL;DATABASE_TO_UPPER=false}"
})
@ActiveProfiles("test")
@CleanDatabase
class QuizAttemptServiceTest {
    @Autowired
    private QuizService quizzes;

    @Autowired
    private EnrollmentService enrollments;

    @Autowired
    private EntityManager entities;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private ObjectMapper json;

    @Test
    void scoresExactSetsAndStoresEveryAttemptInBothResultLists() {
        var refs = createReferences("score");
        enrollments.enroll(refs.courseId(), refs.studentId());
        enrollments.enroll(refs.courseId(), refs.otherStudentId());
        var quiz = quizzes.createQuiz(refs.moduleId(), quizInput("Тест"));
        var otherQuiz = quizzes.createQuiz(refs.otherModuleId(), quizInput("Другой тест"));
        assertThat(quizzes.listQuizResults(quiz.id())).isEmpty();
        assertThat(quizzes.listStudentResults(refs.studentId())).isEmpty();

        var single = quiz.questions().getFirst();
        var multi = quiz.questions().getLast();
        Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var full = quizzes.takeQuiz(quiz.id(), fullAttempt(refs.studentId(), quiz));
        var partial = quizzes.takeQuiz(quiz.id(), new AttemptInput(refs.studentId(),
                List.of(selection(single, 0), selection(multi, 0))));
        var wrong = quizzes.takeQuiz(quiz.id(), new AttemptInput(refs.studentId(),
                List.of(selection(single, 1), selection(multi, 0, 1, 2))));
        var anotherStudent = quizzes.takeQuiz(quiz.id(), fullAttempt(refs.otherStudentId(), quiz));
        var anotherQuiz = quizzes.takeQuiz(otherQuiz.id(), fullAttempt(refs.studentId(), otherQuiz));

        assertThat(full.score()).isEqualTo(2);
        assertThat(full.takenAt()).isBetween(before, Instant.now());
        assertThat(full.quizId()).isEqualTo(quiz.id());
        assertThat(full.studentId()).isEqualTo(refs.studentId());
        assertThat(partial.score()).isEqualTo(1);
        assertThat(wrong.score()).isZero();
        assertThat(List.of(full, partial, wrong)).extracting(QuizSubmissionResponse::id).doesNotHaveDuplicates();
        assertThat(quizzes.listQuizResults(quiz.id())).containsExactly(full, partial, wrong, anotherStudent);
        assertThat(quizzes.listStudentResults(refs.studentId())).containsExactly(full, partial, wrong, anotherQuiz);

        enrollments.unenroll(refs.courseId(), refs.studentId());
        assertThat(quizzes.listStudentResults(refs.studentId())).containsExactly(full, partial, wrong, anotherQuiz);
        assertThatThrownBy(() -> quizzes.updateQuiz(refs.moduleId(), quizInput("Замена")))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> quizzes.deleteQuiz(refs.moduleId())).isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsIncompleteDuplicateOrForeignSelectionsWithoutSavingAnAttempt() throws Exception {
        var refs = createReferences("invalid");
        enrollments.enroll(refs.courseId(), refs.studentId());
        var quiz = quizzes.createQuiz(refs.moduleId(), quizInput("Тест"));
        var foreignQuiz = quizzes.createQuiz(refs.otherModuleId(), quizInput("Другой тест"));
        var single = quiz.questions().getFirst();
        var multi = quiz.questions().getLast();

        assertInvalid(quiz.id(), refs.studentId(), selection(single, 0));
        assertInvalid(quiz.id(), refs.studentId(), selection(single, 0), selection(single, 1));
        assertInvalid(quiz.id(), refs.studentId(), selection(foreignQuiz.questions().getFirst(), 0), selection(multi, 0, 1));
        assertInvalid(quiz.id(), refs.studentId(), selection(single, 0, 1), selection(multi, 0, 1));
        assertInvalid(quiz.id(), refs.studentId(), new Selection(single.id(), selection(multi, 0).optionIds()),
                selection(multi, 0, 1));
        assertThatThrownBy(() -> quizzes.takeQuiz(quiz.id(), new AttemptInput(refs.studentId(),
                List.of(selection(single, 0), selection(multi, 0, 0)))))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> json.readValue("""
                {"studentId":1,"answers":[{"questionId":1,"optionIds":[1]}],"score":100}
                """, AttemptInput.class)).isInstanceOf(UnrecognizedPropertyException.class);

        assertThat(quizzes.listQuizResults(quiz.id())).isEmpty();
        assertThat(quizzes.listStudentResults(refs.studentId())).isEmpty();
    }

    @Test
    void requiresAnActiveEnrollmentInTheQuizCourse() {
        var refs = createReferences("access");
        var quiz = quizzes.createQuiz(refs.moduleId(), quizInput("Тест"));
        var attempt = fullAttempt(refs.studentId(), quiz);
        assertThatThrownBy(() -> quizzes.takeQuiz(quiz.id(), attempt)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> quizzes.takeQuiz(quiz.id(), fullAttempt(refs.teacherId(), quiz)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> quizzes.takeQuiz(quiz.id(), fullAttempt(Long.MAX_VALUE, quiz)))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> quizzes.takeQuiz(Long.MAX_VALUE, attempt)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> quizzes.listQuizResults(Long.MAX_VALUE)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> quizzes.listStudentResults(Long.MAX_VALUE)).isInstanceOf(NotFoundException.class);

        enrollments.enroll(refs.courseId(), refs.studentId());
        enrollments.setEnrollmentStatus(refs.courseId(), refs.studentId(), EnrollmentStatus.COMPLETED);
        assertThatThrownBy(() -> quizzes.takeQuiz(quiz.id(), attempt)).isInstanceOf(ConflictException.class);
        assertThat(quizzes.listQuizResults(quiz.id())).isEmpty();
    }

    @Test
    void replacementAndFirstAttemptUseTheSameQuizVersion() throws Exception {
        var refs = createReferences("race");
        enrollments.enroll(refs.courseId(), refs.studentId());
        var original = quizzes.createQuiz(refs.moduleId(), quizInput("Исходный тест"));
        var start = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var attempt = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    quizzes.takeQuiz(original.id(), fullAttempt(refs.studentId(), original));
                    return true;
                } catch (InvalidInputException exception) {
                    return false;
                }
            });
            var replace = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    quizzes.updateQuiz(refs.moduleId(), quizInput("Новый тест"));
                    return true;
                } catch (ConflictException exception) {
                    return false;
                }
            });
            boolean recorded = attempt.get(10, TimeUnit.SECONDS);
            assertThat(replace.get(10, TimeUnit.SECONDS)).isEqualTo(!recorded);
            if (recorded) {
                assertThat(quizzes.getQuiz(refs.moduleId())).isEqualTo(original);
                assertThat(quizzes.listQuizResults(original.id())).extracting(QuizSubmissionResponse::score)
                        .containsExactly(2);
            } else {
                assertThat(quizzes.getQuiz(refs.moduleId()).title()).isEqualTo("Новый тест");
                assertThat(quizzes.listQuizResults(original.id())).isEmpty();
            }
        }
    }

    private void assertInvalid(Long quizId, Long studentId, Selection... answers) {
        assertThatThrownBy(() -> quizzes.takeQuiz(quizId, new AttemptInput(studentId, List.of(answers))))
                .isInstanceOf(InvalidInputException.class);
    }

    private static AttemptInput fullAttempt(Long studentId, QuizResponse quiz) {
        return new AttemptInput(studentId,
                List.of(selection(quiz.questions().getLast(), 1, 0), selection(quiz.questions().getFirst(), 0)));
    }

    private static Selection selection(QuestionResponse question, int... indexes) {
        return new Selection(question.id(), java.util.Arrays.stream(indexes)
                .mapToObj(index -> question.options().get(index).id()).toList());
    }

    private static QuizInput quizInput(String title) {
        return new QuizInput(title, 5, List.of(
                new QuestionInput("Один", QuestionType.SINGLE_CHOICE,
                        List.of(new AnswerOptionInput("Да", true), new AnswerOptionInput("Нет", false))),
                new QuestionInput("Несколько", QuestionType.MULTIPLE_CHOICE,
                        List.of(new AnswerOptionInput("А", true), new AnswerOptionInput("Б", true),
                                new AnswerOptionInput("В", false)))
        ));
    }

    private References createReferences(String suffix) {
        return transactions.execute(status -> {
            var teacher = new User("Преподаватель", "attempt-teacher-" + suffix + "@example.org", UserRole.TEACHER);
            var student = new User("Студент", "attempt-student-" + suffix + "@example.org", UserRole.STUDENT);
            var otherStudent = new User("Студент", "attempt-other-" + suffix + "@example.org", UserRole.STUDENT);
            var category = new Category("Категория попыток " + suffix);
            List.of(teacher, student, otherStudent, category).forEach(entities::persist);
            var course = new Course("Курс", null, null, null, teacher, category);
            var module = course.addModule("Первый модуль", 1, null);
            var otherModule = course.addModule("Второй модуль", 2, null);
            entities.persist(course);
            entities.flush();
            return new References(course.getId(), module.getId(), otherModule.getId(),
                    teacher.getId(), student.getId(), otherStudent.getId());
        });
    }

    private record References(Long courseId, Long moduleId, Long otherModuleId, Long teacherId, Long studentId,
                              Long otherStudentId) {
    }
}
