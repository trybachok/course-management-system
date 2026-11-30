package org.rybachok;

import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.rybachok.dto.CourseInput;
import org.rybachok.dto.CourseSummary;
import org.rybachok.dto.LessonResponse;
import org.rybachok.dto.ModuleDetail;
import org.rybachok.entity.AnswerOption;
import org.rybachok.entity.Assignment;
import org.rybachok.entity.Category;
import org.rybachok.entity.Course;
import org.rybachok.entity.CourseModule;
import org.rybachok.entity.CourseReview;
import org.rybachok.entity.Enrollment;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.Lesson;
import org.rybachok.entity.Question;
import org.rybachok.entity.QuestionType;
import org.rybachok.entity.Quiz;
import org.rybachok.entity.QuizSubmission;
import org.rybachok.entity.Submission;
import org.rybachok.entity.Tag;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.CourseRepository;
import org.rybachok.service.ConflictException;
import org.rybachok.service.CourseService;
import org.rybachok.service.NotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:course-service;MODE=PostgreSQL;DATABASE_TO_UPPER=false}",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@ActiveProfiles("test")
@CleanDatabase
class CourseServiceTest {
    private static final LocalDate COURSE_DATE = LocalDate.of(2030, 1, 1);

    @Autowired
    private CourseService service;

    @Autowired
    private CourseRepository courses;

    @Autowired
    private EntityManager entities;

    @Autowired
    private TransactionTemplate transactions;

    @Test
    void createsFiltersAndReplacesCourseFieldsAndTags() {
        var refs = createReferences("update");
        var initial = service.create(new CourseInput(" Java ", " Основы ", refs.categoryId(), refs.teacherId(),
                " 4 недели ", COURSE_DATE, List.of(refs.tagId(), refs.otherTagId())));
        assertThat(initial.title()).isEqualTo("Java");
        assertThat(initial.description()).isEqualTo("Основы");
        assertThat(initial.duration()).isEqualTo("4 недели");
        assertThat(initial.startDate()).isEqualTo(COURSE_DATE);
        assertThat(initial.tagIds()).containsExactlyInAnyOrder(refs.tagId(), refs.otherTagId());
        assertThat(service.get(initial.id()).modules()).isEmpty();

        var other = service.create(input(refs.otherCategoryId(), refs.teacherId(), List.of(refs.tagId())));
        assertThat(service.list(refs.categoryId(), refs.tagId())).containsExactly(initial);
        assertThat(service.list(null, refs.tagId())).extracting(CourseSummary::id)
                .containsExactly(initial.id(), other.id());
        assertThat(service.list(refs.otherCategoryId(), refs.otherTagId())).isEmpty();

        var updated = service.update(initial.id(), new CourseInput("Hibernate", null, refs.otherCategoryId(),
                refs.otherTeacherId(), null, null, List.of(refs.otherTagId())));
        assertThat(updated.id()).isEqualTo(initial.id());
        assertThat(updated.teacherId()).isEqualTo(refs.otherTeacherId());
        assertThat(updated.categoryId()).isEqualTo(refs.otherCategoryId());
        assertThat(updated.description()).isNull();
        assertThat(updated.duration()).isNull();
        assertThat(updated.startDate()).isNull();
        assertThat(updated.tagIds()).containsExactly(refs.otherTagId());
        var reloaded = service.get(initial.id());
        assertThat(reloaded.title()).isEqualTo("Hibernate");
        assertThat(reloaded.teacherId()).isEqualTo(refs.otherTeacherId());
        assertThat(reloaded.tagIds()).containsExactly(refs.otherTagId());
        assertThat(service.list(refs.categoryId(), refs.tagId())).isEmpty();

        service.update(initial.id(), input(refs.otherCategoryId(), refs.otherTeacherId(), List.of()));
        assertThat(service.get(initial.id()).tagIds()).isEmpty();
        assertThat(service.list(refs.otherCategoryId(), refs.otherTagId())).isEmpty();
    }

    @Test
    void rejectsMissingReferencesInvalidRoleAndDuplicateTagIds() {
        var refs = createReferences("invalid");
        long absent = Long.MAX_VALUE;
        assertThatThrownBy(() -> service.create(input(absent, refs.teacherId(), List.of())))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.create(input(refs.categoryId(), absent, List.of())))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.create(input(refs.categoryId(), refs.teacherId(), List.of(refs.tagId(), absent))))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.create(input(refs.categoryId(), refs.studentId(), List.of())))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.create(input(refs.categoryId(), refs.teacherId(), List.of(refs.tagId(), refs.tagId()))))
                .isInstanceOf(ConstraintViolationException.class);
        assertThat(service.list(refs.categoryId(), null)).isEmpty();

        var course = service.create(input(refs.categoryId(), refs.teacherId(), List.of(refs.tagId())));
        var invalidUpdate = new CourseInput("Изменение", null, refs.otherCategoryId(),
                refs.otherTeacherId(), null, null, List.of(absent));
        assertThatThrownBy(() -> service.update(course.id(), invalidUpdate)).isInstanceOf(NotFoundException.class);
        assertThat(service.list(refs.categoryId(), refs.tagId())).containsExactly(course);
        assertThatThrownBy(() -> service.update(absent, input(refs.categoryId(), refs.teacherId(), List.of())))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.get(absent)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.delete(absent)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void groupsOrderedLessonsByModuleInThreeQueries() {
        var refs = createReferences("detail");
        var course = service.create(input(refs.categoryId(), refs.teacherId(), List.of(refs.tagId())));
        transactions.executeWithoutResult(status -> {
            Course saved = entities.find(Course.class, course.id());
            var later = saved.addModule("Второй модуль", 2, null);
            later.addLesson("Урок второго модуля", "Материал", null);
            var first = saved.addModule("Первый модуль", 1, null);
            first.addLesson("Первый урок", "Материал", null);
            first.addLesson("Второй урок", "Материал", null);
            saved.addModule("Модуль без уроков", 3, null);
        });

        var statistics = entities.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        long before = statistics.getPrepareStatementCount();
        var detail = service.get(course.id());
        assertThat(statistics.getPrepareStatementCount() - before).isEqualTo(3);
        assertThat(detail.modules()).extracting(ModuleDetail::orderIndex).containsExactly(1, 2, 3);
        var first = detail.modules().getFirst();
        assertThat(first.courseId()).isEqualTo(course.id());
        assertThat(first.lessons()).extracting(LessonResponse::title).containsExactly("Первый урок", "Второй урок");
        assertThat(first.lessons()).extracting(LessonResponse::moduleId).containsOnly(first.id());
        assertThat(detail.modules().get(1).lessons()).extracting(LessonResponse::title)
                .containsExactly("Урок второго модуля");
        assertThat(detail.modules().getLast().lessons()).isEmpty();
    }

    @Test
    void deletesCourseContentAndPreservesReferences() {
        var refs = createReferences("delete");
        var course = service.create(input(refs.categoryId(), refs.teacherId(), List.of(refs.tagId())));
        var otherCourse = service.create(input(refs.categoryId(), refs.teacherId(), List.of(refs.tagId())));
        var content = createContent(course.id());

        service.delete(course.id());

        transactions.executeWithoutResult(status -> {
            assertThat(entities.find(Course.class, course.id())).isNull();
            assertThat(entities.find(CourseModule.class, content.moduleId())).isNull();
            assertThat(entities.find(Lesson.class, content.lessonId())).isNull();
            assertThat(entities.find(Assignment.class, content.assignmentId())).isNull();
            assertThat(entities.find(Quiz.class, content.quizId())).isNull();
            assertThat(entities.find(Question.class, content.questionId())).isNull();
            assertThat(entities.find(AnswerOption.class, content.optionId())).isNull();
            assertThat(entities.find(User.class, refs.teacherId())).isNotNull();
            assertThat(entities.find(Category.class, refs.categoryId())).isNotNull();
            assertThat(entities.find(Tag.class, refs.tagId())).isNotNull();
        });
        assertThat(service.get(otherCourse.id()).tagIds()).containsExactly(refs.tagId());
    }

    @ParameterizedTest
    @EnumSource(History.class)
    void rejectsDeletionWhenAnyKindOfLearningHistoryExists(History kind) {
        var refs = createReferences(kind.name());
        var course = service.create(input(refs.categoryId(), refs.teacherId(), List.of()));
        var content = createContent(course.id());
        transactions.executeWithoutResult(status -> {
            var student = entities.getReference(User.class, refs.studentId());
            var saved = entities.getReference(Course.class, course.id());
            switch (kind) {
                case ENROLLMENT -> entities.persist(new Enrollment(student, saved, COURSE_DATE, EnrollmentStatus.ACTIVE));
                case REVIEW -> entities.persist(new CourseReview(saved, student, 5, null, Instant.EPOCH));
                case SUBMISSION -> {
                    var assignment = entities.getReference(Assignment.class, content.assignmentId());
                    entities.persist(new Submission(student, assignment, "Решение", Instant.EPOCH));
                }
                case QUIZ_ATTEMPT -> {
                    var quiz = entities.getReference(Quiz.class, content.quizId());
                    entities.persist(new QuizSubmission(quiz, student, 1, Instant.EPOCH));
                }
            }
        });

        assertThatThrownBy(() -> service.delete(course.id())).isInstanceOf(ConflictException.class);
        assertThat(service.get(course.id()).modules()).hasSize(1);
        assertThat(courses.existsLearningHistory(course.id())).isTrue();
    }

    private References createReferences(String suffix) {
        return transactions.execute(status -> {
            var teacher = new User("Преподаватель", "course-teacher-" + suffix + "@example.org", UserRole.TEACHER);
            var otherTeacher = new User("Другой преподаватель", "course-other-" + suffix + "@example.org", UserRole.TEACHER);
            var student = new User("Студент", "course-student-" + suffix + "@example.org", UserRole.STUDENT);
            var category = new Category("Категория " + suffix);
            var otherCategory = new Category("Другая категория " + suffix);
            var tag = new Tag("Тег " + suffix);
            var otherTag = new Tag("Другой тег " + suffix);
            List.of(teacher, otherTeacher, student, category, otherCategory, tag, otherTag).forEach(entities::persist);

            return new References(teacher.getId(), otherTeacher.getId(), student.getId(), category.getId(),
                    otherCategory.getId(), tag.getId(), otherTag.getId());
        });
    }

    private Content createContent(Long courseId) {
        return transactions.execute(status -> {
            Course saved = entities.find(Course.class, courseId);
            var module = saved.addModule("Модуль", 1, null);
            var lesson = module.addLesson("Урок", "Материал", null);
            var assignment = lesson.addAssignment("Задание", "Решить задачу", COURSE_DATE, 10);
            var quiz = module.createQuiz("Тест", null);
            var question = quiz.addQuestion("Вопрос", QuestionType.SINGLE_CHOICE);
            var option = question.addOption("Ответ", true);
            entities.flush();
            return new Content(module.getId(), lesson.getId(), assignment.getId(), quiz.getId(),
                    question.getId(), option.getId());
        });
    }

    private static CourseInput input(Long categoryId, Long teacherId, List<Long> tagIds) {
        return new CourseInput("Курс", null, categoryId, teacherId, null, null, tagIds);
    }

    private record References(
            Long teacherId, Long otherTeacherId, Long studentId, Long categoryId, Long otherCategoryId,
            Long tagId, Long otherTagId
    ) {
    }

    private record Content(
            Long moduleId, Long lessonId, Long assignmentId, Long quizId, Long questionId, Long optionId
    ) {
    }

    private enum History {
        ENROLLMENT, REVIEW, SUBMISSION, QUIZ_ATTEMPT
    }
}
