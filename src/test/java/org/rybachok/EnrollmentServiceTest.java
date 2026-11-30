package org.rybachok;

import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.rybachok.dto.CourseSummary;
import org.rybachok.dto.UserResponse;
import org.rybachok.entity.Category;
import org.rybachok.entity.Course;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.QuizSubmission;
import org.rybachok.entity.Submission;
import org.rybachok.entity.Tag;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.EnrollmentRepository;
import org.rybachok.repository.QuizSubmissionRepository;
import org.rybachok.repository.SubmissionRepository;
import org.rybachok.service.ConflictException;
import org.rybachok.service.EnrollmentService;
import org.rybachok.service.NotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:enrollment-service;MODE=PostgreSQL;DATABASE_TO_UPPER=false}"
})
@ActiveProfiles("test")
@CleanDatabase
class EnrollmentServiceTest {
    @Autowired
    private EnrollmentService service;

    @Autowired
    private EnrollmentRepository enrollments;

    @Autowired
    private SubmissionRepository submissions;

    @Autowired
    private QuizSubmissionRepository quizSubmissions;

    @Autowired
    private EntityManager entities;

    @Autowired
    private TransactionTemplate transactions;

    @Test
    void enrollsStudentListsBothSidesAndChangesStatus() {
        var refs = createReferences("lists");
        assertThat(service.listStudents(refs.courseId())).isEmpty();
        assertThat(service.listStudentCourses(refs.studentId())).isEmpty();

        LocalDate before = LocalDate.now(ZoneOffset.UTC);
        var created = service.enroll(refs.courseId(), refs.studentId());
        assertThat(created.id()).isPositive();
        assertThat(created.studentId()).isEqualTo(refs.studentId());
        assertThat(created.courseId()).isEqualTo(refs.courseId());
        assertThat(created.status()).isEqualTo(EnrollmentStatus.ACTIVE);
        assertThat(created.enrollDate()).isBetween(before, LocalDate.now(ZoneOffset.UTC));

        service.enroll(refs.courseId(), refs.otherStudentId());
        service.enroll(refs.otherCourseId(), refs.studentId());
        assertThat(service.listStudents(refs.courseId())).extracting(UserResponse::id)
                .containsExactly(refs.studentId(), refs.otherStudentId());
        assertThat(service.listStudents(refs.otherCourseId())).extracting(UserResponse::id)
                .containsExactly(refs.studentId());
        var courses = service.listStudentCourses(refs.studentId());
        assertThat(courses).extracting(CourseSummary::id).containsExactly(refs.courseId(), refs.otherCourseId());
        assertThat(courses.getFirst().tagIds()).containsExactly(refs.tagId());
        assertThat(service.listStudentCourses(refs.otherStudentId()))
                .extracting(CourseSummary::id).containsExactly(refs.courseId());

        var completed = service.setEnrollmentStatus(refs.courseId(), refs.studentId(), EnrollmentStatus.COMPLETED);
        assertThat(completed.id()).isEqualTo(created.id());
        assertThat(completed.enrollDate()).isEqualTo(created.enrollDate());
        assertThat(completed.status()).isEqualTo(EnrollmentStatus.COMPLETED);
        assertThat(enrollments.findByCourse_IdAndStudent_Id(refs.courseId(), refs.studentId()))
                .hasValueSatisfying(record -> assertThat(record.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED));
        assertThat(service.listStudentCourses(refs.studentId())).containsExactlyElementsOf(courses);
        assertThat(service.setEnrollmentStatus(refs.courseId(), refs.studentId(), EnrollmentStatus.ACTIVE))
                .isEqualTo(created);
    }

    @Test
    void rejectsMissingReferencesInvalidRoleAndDuplicateEnrollment() {
        var refs = createReferences("validation");
        long absent = Long.MAX_VALUE;
        assertThatThrownBy(() -> service.enroll(absent, refs.studentId())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.enroll(refs.courseId(), absent)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.enroll(refs.courseId(), refs.teacherId())).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.enroll(0L, refs.studentId())).isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> service.listStudents(absent)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.listStudentCourses(absent)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.unenroll(refs.courseId(), refs.studentId())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.setEnrollmentStatus(refs.courseId(), refs.studentId(), EnrollmentStatus.ACTIVE))
                .isInstanceOf(NotFoundException.class);

        service.enroll(refs.courseId(), refs.studentId());
        assertThatThrownBy(() -> service.enroll(refs.courseId(), refs.studentId())).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.setEnrollmentStatus(refs.courseId(), refs.studentId(), null))
                .isInstanceOf(ConstraintViolationException.class);
        assertThat(service.listStudents(refs.courseId())).extracting(UserResponse::id).containsExactly(refs.studentId());
    }

    @Test
    void unenrollsFromOnlyOneCourseAndPreservesSubmissionsAndQuizScores() {
        var refs = createReferences("history");
        var original = service.enroll(refs.courseId(), refs.studentId());
        service.enroll(refs.courseId(), refs.otherStudentId());
        service.enroll(refs.otherCourseId(), refs.studentId());
        transactions.executeWithoutResult(status -> {
            var course = entities.find(Course.class, refs.courseId());
            var student = entities.getReference(User.class, refs.studentId());
            var module = course.addModule("Модуль", 1, null);
            var lesson = module.addLesson("Урок", "Материал", null);
            var assignment = lesson.addAssignment("Задание", "Описание", LocalDate.of(2030, 1, 1), 10);
            var quiz = module.createQuiz("Тест", null);
            entities.flush();
            entities.persist(new Submission(student, assignment, "Решение", Instant.EPOCH));
            entities.persist(new QuizSubmission(quiz, student, 2, Instant.EPOCH));
        });

        service.unenroll(refs.courseId(), refs.studentId());

        assertThat(enrollments.findById(original.id())).isEmpty();
        assertThat(service.listStudents(refs.courseId())).extracting(UserResponse::id).containsExactly(refs.otherStudentId());
        assertThat(service.listStudentCourses(refs.studentId())).extracting(CourseSummary::id)
                .containsExactly(refs.otherCourseId());
        assertThat(submissions.findByStudent_IdOrderByIdAsc(refs.studentId()))
                .extracting(Submission::getContent).containsExactly("Решение");
        assertThat(quizSubmissions.findByStudent_IdOrderByIdAsc(refs.studentId()))
                .extracting(QuizSubmission::getScore).containsExactly(2);

        var rejoined = service.enroll(refs.courseId(), refs.studentId());
        assertThat(rejoined.id()).isNotEqualTo(original.id());
        assertThat(rejoined.status()).isEqualTo(EnrollmentStatus.ACTIVE);
    }

    @Test
    void createsOnlyOneEnrollmentForConcurrentRequests() throws Exception {
        var refs = createReferences("race");
        var start = new CyclicBarrier(2);
        Callable<Boolean> enroll = () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                service.enroll(refs.courseId(), refs.studentId());
                return true;
            } catch (ConflictException exception) {
                return false;
            }
        };

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(enroll);
            var second = executor.submit(enroll);
            assertThat(new Boolean[]{first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(service.listStudents(refs.courseId())).extracting(UserResponse::id).containsExactly(refs.studentId());
    }

    private References createReferences(String suffix) {
        return transactions.execute(status -> {
            var teacher = new User("Преподаватель", "enrollment-teacher-" + suffix + "@example.org", UserRole.TEACHER);
            var student = new User("Студент", "enrollment-student-" + suffix + "@example.org", UserRole.STUDENT);
            var otherStudent = new User("Другой студент", "enrollment-other-" + suffix + "@example.org", UserRole.STUDENT);
            var category = new Category("Категория " + suffix);
            var tag = new Tag("Тег " + suffix);
            entities.persist(teacher);
            entities.persist(student);
            entities.persist(otherStudent);
            entities.persist(category);
            entities.persist(tag);
            var course = new Course("Курс", null, null, null, teacher, category);
            course.addTag(tag);
            var otherCourse = new Course("Другой курс", null, null, null, teacher, category);
            entities.persist(course);
            entities.persist(otherCourse);
            return new References(course.getId(), otherCourse.getId(), teacher.getId(), student.getId(),
                    otherStudent.getId(), tag.getId());
        });
    }

    private record References(
            Long courseId, Long otherCourseId, Long teacherId, Long studentId, Long otherStudentId, Long tagId
    ) {
    }
}
