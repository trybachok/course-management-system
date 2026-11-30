package org.rybachok.service;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.rybachok.dto.CreateReviewInput;
import org.rybachok.dto.ReviewInput;
import org.rybachok.dto.ReviewResponse;
import org.rybachok.entity.CourseReview;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.repository.CourseRepository;
import org.rybachok.repository.CourseReviewRepository;
import org.rybachok.repository.EnrollmentRepository;
import org.rybachok.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Validated
public class ReviewService {
    private static final String COURSE_NOT_FOUND = "Курс не найден";
    private static final String ALREADY_REVIEWED = "Студент уже оставил отзыв об этом курсе";

    private final CourseReviewRepository reviews;
    private final CourseRepository courses;
    private final UserRepository users;
    private final EnrollmentRepository enrollments;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public ReviewService(
            CourseReviewRepository reviews, CourseRepository courses, UserRepository users,
            EnrollmentRepository enrollments, TransactionTemplate transactions, Clock clock
    ) {
        this.reviews = reviews;
        this.courses = courses;
        this.users = users;
        this.enrollments = enrollments;
        this.transactions = transactions;
        this.clock = clock;
    }

    public ReviewResponse createReview(@NotNull @Positive Long courseId, @NotNull @Valid CreateReviewInput input) {
        Long studentId = input.studentId();
        try {
            return transactions.execute(status -> {
                var course = courses.findById(courseId).orElseThrow(() -> new NotFoundException(COURSE_NOT_FOUND));
                var student = users.findById(studentId)
                        .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
                enrollments.findForUpdateByCourseIdAndStudentId(courseId, studentId)
                        .filter(enrollment -> enrollment.getStatus() == EnrollmentStatus.COMPLETED)
                        .orElseThrow(() -> new ConflictException("Оставить отзыв можно после завершения курса"));
                if (reviews.existsByCourse_IdAndStudent_Id(courseId, studentId)) {
                    throw new ConflictException(ALREADY_REVIEWED);
                }

                var createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
                var review = new CourseReview(course, student, input.rating(), input.comment(), createdAt);
                return ReviewResponse.from(reviews.save(review));
            });
        } catch (DataIntegrityViolationException exception) {
            if (reviews.existsByCourse_IdAndStudent_Id(courseId, studentId)) {
                throw new ConflictException(ALREADY_REVIEWED, exception);
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> listReviews(@NotNull @Positive Long courseId) {
        if (!courses.existsById(courseId)) {
            throw new NotFoundException(COURSE_NOT_FOUND);
        }
        return reviews.findByCourse_IdOrderByIdAsc(courseId).stream().map(ReviewResponse::from).toList();
    }

    @Transactional
    public ReviewResponse updateReview(@NotNull @Positive Long id, @NotNull @Valid ReviewInput input) {
        var review = lockReview(id);
        review.update(input.rating(), input.comment());
        return ReviewResponse.from(review);
    }

    @Transactional
    public void deleteReview(@NotNull @Positive Long id) {
        reviews.delete(lockReview(id));
    }

    private CourseReview lockReview(Long id) {
        return reviews.findForUpdateById(id).orElseThrow(() -> new NotFoundException("Отзыв не найден"));
    }
}
