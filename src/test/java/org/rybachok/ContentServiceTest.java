package org.rybachok;

import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.rybachok.dto.CourseInput;
import org.rybachok.dto.LessonInput;
import org.rybachok.dto.LessonResponse;
import org.rybachok.dto.ModuleDetail;
import org.rybachok.dto.ModuleInput;
import org.rybachok.dto.ModuleResponse;
import org.rybachok.entity.AnswerOption;
import org.rybachok.entity.Assignment;
import org.rybachok.entity.Category;
import org.rybachok.entity.CourseModule;
import org.rybachok.entity.Lesson;
import org.rybachok.entity.QuestionType;
import org.rybachok.entity.Quiz;
import org.rybachok.entity.QuizSubmission;
import org.rybachok.entity.Submission;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.service.ConflictException;
import org.rybachok.service.ContentService;
import org.rybachok.service.CourseService;
import org.rybachok.service.NotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:content-service;MODE=PostgreSQL;DATABASE_TO_UPPER=false}"
})
@ActiveProfiles("test")
@CleanDatabase
class ContentServiceTest {
    @Autowired
    private ContentService content;

    @Autowired
    private CourseService courses;

    @Autowired
    private EntityManager entities;

    @Autowired
    private TransactionTemplate transactions;

    @Test
    void createsReordersReadsAndDeletesModulesWithinTheirCourse() {
        Long courseId = createCourse("modules");
        Long otherCourseId = createCourse("other");
        assertThat(content.listModules(courseId)).isEmpty();

        var second = content.createModule(courseId, new ModuleInput(" Второй ", " Описание ", 2));
        var first = content.createModule(courseId, new ModuleInput("Первый", null, 1));
        content.createModule(otherCourseId, new ModuleInput("Другой курс", null, 1));
        assertThat(second.title()).isEqualTo("Второй");
        assertThat(second.description()).isEqualTo("Описание");
        assertThat(content.getModule(second.id())).isEqualTo(second);
        assertThat(content.listModules(courseId)).containsExactly(first, second);
        assertThatThrownBy(() -> content.createModule(courseId, new ModuleInput("Дубликат", null, 1)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> content.updateModule(second.id(), new ModuleInput("Дубликат", null, 1)))
                .isInstanceOf(ConflictException.class);
        assertThat(content.getModule(second.id())).isEqualTo(second);

        var samePosition = content.updateModule(second.id(), new ModuleInput("Новое название", null, 2));
        assertThat(samePosition.description()).isNull();
        var moved = content.updateModule(first.id(), new ModuleInput("Перемещённый", null, 3));
        assertThat(moved.courseId()).isEqualTo(courseId);
        assertThat(content.listModules(courseId)).containsExactly(samePosition, moved);

        content.deleteModule(moved.id());
        assertThat(content.listModules(courseId)).containsExactly(samePosition);
        assertThatThrownBy(() -> content.getModule(moved.id())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void createsReplacesAndDeletesLessonsAndReturnsThemInCourseDetail() {
        Long courseId = createCourse("lessons");
        var second = content.createModule(courseId, new ModuleInput("Второй", null, 2));
        var first = content.createModule(courseId, new ModuleInput("Первый", null, 1));
        assertThat(content.listLessons(first.id())).isEmpty();

        var firstLesson = content.createLesson(first.id(),
                new LessonInput(" Урок 1 ", " Материал ", " https://example.org/video "));
        var nextLesson = content.createLesson(first.id(), new LessonInput("Урок 2", "Материал", null));
        var otherLesson = content.createLesson(second.id(), new LessonInput("Урок второго модуля", "Материал", null));
        assertThat(content.getLesson(firstLesson.id()).content()).isEqualTo("Материал");
        assertThat(firstLesson.videoUrl()).isEqualTo("https://example.org/video");
        assertThat(content.listLessons(first.id())).containsExactly(firstLesson, nextLesson);

        var updated = content.updateLesson(firstLesson.id(), new LessonInput("Новый заголовок", "Новый материал", null));
        assertThat(updated.moduleId()).isEqualTo(first.id());
        assertThat(updated.videoUrl()).isNull();
        var detail = courses.get(courseId);
        assertThat(detail.modules()).extracting(ModuleDetail::orderIndex).containsExactly(1, 2);
        assertThat(detail.modules().getFirst().lessons()).containsExactly(updated, nextLesson);
        assertThat(detail.modules().getLast().lessons()).containsExactly(otherLesson);
        assertThat(detail.modules().getFirst().lessons()).extracting(LessonResponse::moduleId).containsOnly(first.id());

        content.deleteLesson(updated.id());
        assertThat(content.listLessons(first.id())).containsExactly(nextLesson);
        assertThatThrownBy(() -> content.getLesson(updated.id())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void rejectsInvalidInputAndMissingParentsOrContent() {
        long absent = Long.MAX_VALUE;
        var validModule = new ModuleInput("Модуль", null, 1);
        var validLesson = new LessonInput("Урок", "Материал", null);
        assertThatThrownBy(() -> content.createModule(absent, validModule)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> content.listModules(absent)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> content.updateModule(absent, validModule)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> content.deleteModule(absent)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> content.createLesson(absent, validLesson)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> content.listLessons(absent)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> content.updateLesson(absent, validLesson)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> content.deleteLesson(absent)).isInstanceOf(NotFoundException.class);

        Long courseId = createCourse("validation");
        assertThatThrownBy(() -> content.createModule(courseId, new ModuleInput("Модуль", null, 0)))
                .isInstanceOf(ConstraintViolationException.class);
        var module = content.createModule(courseId, validModule);
        assertThatThrownBy(() -> content.createLesson(module.id(), new LessonInput("Урок", "  ", null)))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> content.createLesson(module.id(),
                new LessonInput("Урок", "Материал", "ftp://example.org/video")))
                .isInstanceOf(ConstraintViolationException.class);
        assertThat(content.listLessons(module.id())).isEmpty();
    }

    @Test
    void deletesContentWithoutHistoryAndProtectsBranchesWithSubmissionsOrQuizResults() {
        Long courseId = createCourse("delete");
        var submitted = content.createModule(courseId, new ModuleInput("Модуль с работой", null, 1));
        var tested = content.createModule(courseId, new ModuleInput("Модуль с результатом теста", null, 2));
        var free = content.createModule(courseId, new ModuleInput("Свободный модуль", null, 3));
        var lessonInput = new LessonInput("Урок", "Материал", null);
        var submittedLesson = content.createLesson(submitted.id(), lessonInput);
        var freeLesson = content.createLesson(submitted.id(), lessonInput);
        var testedLesson = content.createLesson(tested.id(), lessonInput);
        var freeModuleLesson = content.createLesson(free.id(), lessonInput);

        var cascadeIds = transactions.execute(status -> {
            var student = new User("Студент", "content-student@example.org", UserRole.STUDENT);
            entities.persist(student);
            var deadline = LocalDate.of(2030, 1, 1);
            var assignment = entities.find(Lesson.class, submittedLesson.id())
                    .addAssignment("Задание", "Описание", deadline, 10);
            var freeAssignment = entities.find(Lesson.class, freeLesson.id())
                    .addAssignment("Задание", "Описание", deadline, 10);
            var freeModuleAssignment = entities.find(Lesson.class, freeModuleLesson.id())
                    .addAssignment("Задание", "Описание", deadline, 10);
            var testedQuiz = entities.find(CourseModule.class, tested.id()).createQuiz("Тест", null);
            var freeQuiz = entities.find(CourseModule.class, free.id()).createQuiz("Тест", null);
            var option = freeQuiz.addQuestion("Вопрос", QuestionType.SINGLE_CHOICE).addOption("Ответ", true);
            entities.flush();
            entities.persist(new Submission(student, assignment, "Решение", Instant.EPOCH));
            entities.persist(new QuizSubmission(testedQuiz, student, 1, Instant.EPOCH));
            return new CascadeIds(freeAssignment.getId(), freeModuleAssignment.getId(), freeQuiz.getId(), option.getId());
        });

        assertThatThrownBy(() -> content.deleteLesson(submittedLesson.id())).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> content.deleteModule(submitted.id())).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> content.deleteModule(tested.id())).isInstanceOf(ConflictException.class);

        content.deleteLesson(freeLesson.id());
        content.deleteLesson(testedLesson.id());
        content.deleteModule(free.id());

        assertThat(content.listLessons(submitted.id())).containsExactly(submittedLesson);
        assertThat(content.listLessons(tested.id())).isEmpty();
        assertThat(content.listModules(courseId)).containsExactly(submitted, tested);
        transactions.executeWithoutResult(status -> {
            assertThat(entities.find(Assignment.class, cascadeIds.lessonAssignmentId())).isNull();
            assertThat(entities.find(Assignment.class, cascadeIds.moduleAssignmentId())).isNull();
            assertThat(entities.find(Quiz.class, cascadeIds.quizId())).isNull();
            assertThat(entities.find(AnswerOption.class, cascadeIds.optionId())).isNull();
            assertThat(entities.find(Lesson.class, freeModuleLesson.id())).isNull();
        });
    }

    @Test
    void allowsOnlyOneOfTwoConcurrentWritesToTheSamePosition() throws Exception {
        Long courseId = createCourse("race");
        var first = content.createModule(courseId, new ModuleInput("Первый", null, 1));
        var second = content.createModule(courseId, new ModuleInput("Второй", null, 2));
        var start = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstUpdate = executor.submit(moveToThirdPosition(first, start));
            var secondUpdate = executor.submit(moveToThirdPosition(second, start));
            assertThat(new Boolean[]{firstUpdate.get(10, TimeUnit.SECONDS), secondUpdate.get(10, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(content.listModules(courseId)).filteredOn(module -> module.orderIndex() == 3).hasSize(1);
    }

    private Callable<Boolean> moveToThirdPosition(ModuleResponse module, CyclicBarrier start) {
        return () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                content.updateModule(module.id(), new ModuleInput(module.title(), null, 3));
                return true;
            } catch (ConflictException exception) {
                return false;
            }
        };
    }

    private Long createCourse(String suffix) {
        return transactions.execute(status -> {
            var teacher = new User("Преподаватель", "content-" + suffix + "@example.org", UserRole.TEACHER);
            var category = new Category("Категория " + suffix);
            entities.persist(teacher);
            entities.persist(category);
            return courses.create(new CourseInput("Курс", null, category.getId(), teacher.getId(),
                    null, null, List.of())).id();
        });
    }

    private record CascadeIds(Long lessonAssignmentId, Long moduleAssignmentId, Long quizId, Long optionId) {
    }
}
