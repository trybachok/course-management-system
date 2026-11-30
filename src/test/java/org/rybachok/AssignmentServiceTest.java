package org.rybachok;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.rybachok.dto.AssignmentInput;
import org.rybachok.dto.CourseInput;
import org.rybachok.dto.GradeInput;
import org.rybachok.dto.SubmissionInput;
import org.rybachok.entity.Category;
import org.rybachok.entity.Course;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.service.AssignmentService;
import org.rybachok.service.ConflictException;
import org.rybachok.service.CourseService;
import org.rybachok.service.EnrollmentService;
import org.rybachok.service.InvalidInputException;
import org.rybachok.service.NotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:assignment-service;MODE=PostgreSQL;DATABASE_TO_UPPER=false}"
})
@ActiveProfiles("test")
@CleanDatabase
class AssignmentServiceTest {
    @Autowired
    private AssignmentService service;

    @Autowired
    private EnrollmentService enrollments;

    @Autowired
    private CourseService courses;

    @Autowired
    private EntityManager entities;

    @Autowired
    private TransactionTemplate transactions;

    @Test
    void createsListsUpdatesAndDeletesAssignment() {
        var refs = fixture("crud");
        var date = today().plusDays(1);
        assertThat(service.listAssignments(refs.lessonId())).isEmpty();
        var created = service.createAssignment(refs.lessonId(), new AssignmentInput(" Задание ", " Условие ", date, 10));
        assertThat(created.title()).isEqualTo("Задание");
        assertThat(created.description()).isEqualTo("Условие");
        assertThat(service.getAssignment(created.id())).isEqualTo(created);
        assertThat(service.listAssignments(refs.lessonId())).containsExactly(created);
        assertThat(service.listStudentAssignments(refs.studentId())).isEmpty();

        enrollments.enroll(refs.courseId(), refs.studentId());
        var updated = service.updateAssignment(created.id(), new AssignmentInput("Новое", "Описание", date.plusDays(1), 8));
        assertThat(updated.lessonId()).isEqualTo(refs.lessonId());
        assertThat(updated.dueDate()).isEqualTo(date.plusDays(1));
        assertThat(service.listStudentAssignments(refs.studentId())).containsExactly(updated);
        assertThat(service.listStudentAssignments(refs.otherStudentId())).isEmpty();

        service.deleteAssignment(created.id());
        assertThat(service.listStudentAssignments(refs.studentId())).isEmpty();
        assertThatThrownBy(() -> service.getAssignment(created.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.listAssignments(Long.MAX_VALUE)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void requiresActiveStudentAndAcceptsWorkOnTheUtcDueDate() {
        var refs = fixture("deadline");
        var assignment = service.createAssignment(refs.lessonId(), input(today(), 10));
        var expired = service.createAssignment(refs.lessonId(), input(today().minusDays(1), 10));
        var submission = new SubmissionInput(refs.studentId(), " Решение ");
        assertThatThrownBy(() -> service.submitWork(assignment.id(), submission)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.submitWork(assignment.id(), new SubmissionInput(refs.teacherId(), "Работа")))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.submitWork(assignment.id(), new SubmissionInput(Long.MAX_VALUE, "Работа")))
                .isInstanceOf(NotFoundException.class);

        enrollments.enroll(refs.courseId(), refs.studentId());
        enrollments.setEnrollmentStatus(refs.courseId(), refs.studentId(), EnrollmentStatus.COMPLETED);
        assertThatThrownBy(() -> service.submitWork(assignment.id(), submission)).isInstanceOf(ConflictException.class);
        enrollments.setEnrollmentStatus(refs.courseId(), refs.studentId(), EnrollmentStatus.ACTIVE);
        assertThatThrownBy(() -> service.submitWork(expired.id(), submission)).isInstanceOf(ConflictException.class);
        Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var work = service.submitWork(assignment.id(), submission);

        assertThat(work.content()).isEqualTo("Решение");
        assertThat(work.submittedAt()).isBetween(before, Instant.now());
        assertThat(work.score()).isNull();
        assertThat(work.feedback()).isNull();
        assertThat(service.listAssignmentSubmissions(assignment.id())).containsExactly(work);
        assertThat(service.listStudentSubmissions(refs.studentId())).containsExactly(work);
        assertThatThrownBy(() -> service.submitWork(assignment.id(), submission)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.deleteAssignment(assignment.id())).isInstanceOf(ConflictException.class);
        assertThat(service.listAssignmentSubmissions(expired.id())).isEmpty();
    }

    @Test
    void gradesByCurrentTeacherAndProtectsExistingScores() {
        var refs = fixture("grade");
        var date = today().plusDays(1);
        var assignment = service.createAssignment(refs.lessonId(), input(date, 10));
        enrollments.enroll(refs.courseId(), refs.studentId());
        var work = service.submitWork(assignment.id(), new SubmissionInput(refs.studentId(), "Решение"));

        assertThatThrownBy(() -> service.gradeSubmission(work.id(), new GradeInput(refs.otherTeacherId(), 10, null)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.gradeSubmission(work.id(), new GradeInput(refs.teacherId(), 11, null)))
                .isInstanceOf(InvalidInputException.class);
        assertThat(service.listStudentSubmissions(refs.studentId()).getFirst().score()).isNull();

        var zero = service.gradeSubmission(work.id(), new GradeInput(refs.teacherId(), 0, " Комментарий "));
        assertThat(zero.score()).isZero();
        assertThat(zero.feedback()).isEqualTo("Комментарий");
        assertThat(service.listAssignmentSubmissions(assignment.id())).containsExactly(zero);
        var full = service.gradeSubmission(work.id(), new GradeInput(refs.teacherId(), 10, null));
        assertThat(full.score()).isEqualTo(10);
        assertThat(full.feedback()).isNull();
        assertThatThrownBy(() -> service.updateAssignment(assignment.id(), input(date, 9)))
                .isInstanceOf(ConflictException.class);
        assertThat(service.getAssignment(assignment.id()).maxScore()).isEqualTo(10);
        enrollments.unenroll(refs.courseId(), refs.studentId());
        assertThat(service.listStudentAssignments(refs.studentId())).isEmpty();
        assertThat(service.listAssignmentSubmissions(assignment.id())).containsExactly(full);
        assertThat(service.listStudentSubmissions(refs.studentId())).containsExactly(full);

        var course = courses.get(refs.courseId());
        courses.update(course.id(), new CourseInput(course.title(), null, course.categoryId(),
                refs.otherTeacherId(), null, null, List.of()));
        assertThatThrownBy(() -> service.gradeSubmission(work.id(), new GradeInput(refs.teacherId(), 9, null)))
                .isInstanceOf(ConflictException.class);
        assertThat(service.gradeSubmission(work.id(), new GradeInput(refs.otherTeacherId(), 9, null)).score())
                .isEqualTo(9);
    }

    @Test
    void acceptsOneOfTwoConcurrentSubmissions() throws Exception {
        var refs = fixture("race");
        var assignment = service.createAssignment(refs.lessonId(), input(today().plusDays(1), 10));
        enrollments.enroll(refs.courseId(), refs.studentId());
        var start = new CyclicBarrier(2);
        Callable<Boolean> submit = () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                service.submitWork(assignment.id(), new SubmissionInput(refs.studentId(), "Решение"));
                return true;
            } catch (ConflictException exception) {
                return false;
            }
        };

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(submit);
            var second = executor.submit(submit);
            assertThat(new Boolean[]{first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(service.listAssignmentSubmissions(assignment.id())).hasSize(1);
    }

    @Test
    void concurrentGradingAndMaxScoreReductionKeepTheGradeWithinTheLimit() throws Exception {
        var refs = fixture("score-race");
        var date = today().plusDays(1);
        var assignment = service.createAssignment(refs.lessonId(), input(date, 10));
        enrollments.enroll(refs.courseId(), refs.studentId());
        var work = service.submitWork(assignment.id(), new SubmissionInput(refs.studentId(), "Решение"));
        var start = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var grade = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    service.gradeSubmission(work.id(), new GradeInput(refs.teacherId(), 10, null));
                    return true;
                } catch (InvalidInputException exception) {
                    return false;
                }
            });
            var lowerMaximum = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    service.updateAssignment(assignment.id(), input(date, 5));
                    return true;
                } catch (ConflictException exception) {
                    return false;
                }
            });
            boolean graded = grade.get(10, TimeUnit.SECONDS);
            assertThat(lowerMaximum.get(10, TimeUnit.SECONDS)).isEqualTo(!graded);
            assertThat(service.getAssignment(assignment.id()).maxScore()).isEqualTo(graded ? 10 : 5);
            assertThat(service.listAssignmentSubmissions(assignment.id()).getFirst().score())
                    .isEqualTo(graded ? 10 : null);
        }
    }

    private References fixture(String suffix) {
        return transactions.execute(status -> {
            var teacher = new User("Преподаватель", "assignment-teacher-" + suffix + "@example.org", UserRole.TEACHER);
            var otherTeacher = new User("Преподаватель", "assignment-other-teacher-" + suffix + "@example.org", UserRole.TEACHER);
            var student = new User("Студент", "assignment-student-" + suffix + "@example.org", UserRole.STUDENT);
            var otherStudent = new User("Студент", "assignment-other-student-" + suffix + "@example.org", UserRole.STUDENT);
            var category = new Category("Категория заданий " + suffix);
            entities.persist(teacher);
            entities.persist(otherTeacher);
            entities.persist(student);
            entities.persist(otherStudent);
            entities.persist(category);
            var course = new Course("Курс", null, null, null, teacher, category);
            var lesson = course.addModule("Модуль", 1, null).addLesson("Урок", "Материал", null);
            entities.persist(course);
            entities.flush();
            return new References(course.getId(), lesson.getId(), teacher.getId(), otherTeacher.getId(),
                    student.getId(), otherStudent.getId());
        });
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    private static AssignmentInput input(LocalDate date, int maxScore) {
        return new AssignmentInput("Задание", "Описание", date, maxScore);
    }

    private record References(
            Long courseId, Long lessonId, Long teacherId, Long otherTeacherId, Long studentId, Long otherStudentId
    ) {
    }
}
