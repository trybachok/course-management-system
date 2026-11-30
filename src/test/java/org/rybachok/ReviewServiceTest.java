package org.rybachok;

import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.rybachok.dto.CreateReviewInput;
import org.rybachok.dto.ReviewInput;
import org.rybachok.entity.Category;
import org.rybachok.entity.Course;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.service.ConflictException;
import org.rybachok.service.EnrollmentService;
import org.rybachok.service.NotFoundException;
import org.rybachok.service.ReviewService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:reviews;MODE=PostgreSQL;DATABASE_TO_UPPER=false}"
})
@ActiveProfiles("test")
@CleanDatabase
class ReviewServiceTest {
    @Autowired private ReviewService reviews;
    @Autowired private EnrollmentService enrollments;
    @Autowired private EntityManager entities;
    @Autowired private TransactionTemplate transactions;

    @Test
    void createsListsUpdatesAndDeletesByCourse() {
        var refs = fixture("crud");
        complete(refs.courseId(), refs.studentId());
        complete(refs.otherCourseId(), refs.studentId());
        complete(refs.courseId(), refs.otherStudentId());
        assertThat(reviews.listReviews(refs.courseId())).isEmpty();

        Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var first = reviews.createReview(refs.courseId(), new CreateReviewInput(refs.studentId(), 1, " Отзыв "));
        var second = reviews.createReview(refs.courseId(), new CreateReviewInput(refs.otherStudentId(), 5, null));
        var unrelated = reviews.createReview(refs.otherCourseId(), new CreateReviewInput(refs.studentId(), 5, null));
        assertThat(first.comment()).isEqualTo("Отзыв");
        assertThat(first.createdAt()).isBetween(before, Instant.now());
        assertThatThrownBy(() -> reviews.createReview(refs.courseId(), new CreateReviewInput(refs.studentId(), 5, null)))
                .isInstanceOf(ConflictException.class);
        assertThat(reviews.listReviews(refs.courseId())).containsExactly(first, second);

        enrollments.unenroll(refs.courseId(), refs.studentId());
        var updated = reviews.updateReview(first.id(), new ReviewInput(5, null));
        assertThat(updated.id()).isEqualTo(first.id());
        assertThat(updated.rating()).isEqualTo(5);
        assertThat(updated.comment()).isNull();
        assertThat(updated.studentId()).isEqualTo(first.studentId());
        assertThat(updated.courseId()).isEqualTo(first.courseId());
        assertThat(updated.createdAt()).isEqualTo(first.createdAt());

        assertThat(reviews.listReviews(refs.courseId())).containsExactly(updated, second);
        reviews.deleteReview(first.id());
        assertThat(reviews.listReviews(refs.courseId())).containsExactly(second);
        assertThat(reviews.listReviews(refs.otherCourseId())).containsExactly(unrelated);
        assertThatThrownBy(() -> reviews.deleteReview(first.id())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void validatesRatingsAndRequiresCompletedEnrollment() {
        var refs = fixture("validation");
        var input = new CreateReviewInput(refs.studentId(), 3, null);
        assertThatThrownBy(() -> reviews.createReview(Long.MAX_VALUE, input)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> reviews.listReviews(Long.MAX_VALUE)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> reviews.createReview(refs.courseId(), new CreateReviewInput(Long.MAX_VALUE, 3, null)))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> reviews.createReview(refs.courseId(), input)).isInstanceOf(ConflictException.class);
        enrollments.enroll(refs.courseId(), refs.studentId());
        assertThatThrownBy(() -> reviews.createReview(refs.courseId(), input)).isInstanceOf(ConflictException.class);
        enrollments.setEnrollmentStatus(refs.courseId(), refs.studentId(), EnrollmentStatus.COMPLETED);

        for (int invalid : new int[]{0, 6}) {
            assertThatThrownBy(() -> reviews.createReview(refs.courseId(),
                    new CreateReviewInput(refs.studentId(), invalid, null)))
                    .isInstanceOf(ConstraintViolationException.class);
        }
        assertThat(reviews.listReviews(refs.courseId())).isEmpty();
        var created = reviews.createReview(refs.courseId(), input);
        for (int invalid : new int[]{0, 6}) {
            assertThatThrownBy(() -> reviews.updateReview(created.id(), new ReviewInput(invalid, null)))
                    .isInstanceOf(ConstraintViolationException.class);
        }
        assertThatThrownBy(() -> reviews.updateReview(Long.MAX_VALUE, new ReviewInput(4, null)))
                .isInstanceOf(NotFoundException.class);
        assertThat(reviews.listReviews(refs.courseId())).containsExactly(created);
    }

    @Test
    void concurrentRequestsSaveOnlyOneReview() throws Exception {
        var refs = fixture("race");
        complete(refs.courseId(), refs.studentId());
        var start = new CyclicBarrier(2);
        Callable<Boolean> create = () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                reviews.createReview(refs.courseId(), new CreateReviewInput(refs.studentId(), 5, null));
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
        assertThat(reviews.listReviews(refs.courseId())).hasSize(1);
    }

    private void complete(Long courseId, Long studentId) {
        enrollments.enroll(courseId, studentId);
        enrollments.setEnrollmentStatus(courseId, studentId, EnrollmentStatus.COMPLETED);
    }

    private References fixture(String suffix) {
        return transactions.execute(status -> {
            var teacher = new User("Преподаватель", "review-teacher-" + suffix + "@example.org", UserRole.TEACHER);
            var student = new User("Студент", "review-student-" + suffix + "@example.org", UserRole.STUDENT);
            var otherStudent = new User("Студент", "review-other-" + suffix + "@example.org", UserRole.STUDENT);
            var category = new Category("Отзывы " + suffix);
            entities.persist(teacher);
            entities.persist(student);
            entities.persist(otherStudent);
            entities.persist(category);
            var course = new Course("Курс", null, null, null, teacher, category);
            var otherCourse = new Course("Другой курс", null, null, null, teacher, category);
            entities.persist(course);
            entities.persist(otherCourse);
            return new References(course.getId(), otherCourse.getId(), student.getId(), otherStudent.getId());
        });
    }

    private record References(Long courseId, Long otherCourseId, Long studentId, Long otherStudentId) {
    }
}
