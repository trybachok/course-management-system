package org.rybachok.service;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.rybachok.dto.CourseSummary;
import org.rybachok.dto.EnrollmentResponse;
import org.rybachok.dto.UserResponse;
import org.rybachok.entity.Enrollment;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.CourseRepository;
import org.rybachok.repository.EnrollmentRepository;
import org.rybachok.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

@Service
@Validated
public class EnrollmentService {
    private static final String COURSE_NOT_FOUND = "Курс не найден";
    private static final String USER_NOT_FOUND = "Пользователь не найден";
    private static final String ALREADY_ENROLLED = "Студент уже записан на этот курс";

    private final EnrollmentRepository enrollments;
    private final CourseRepository courses;
    private final UserRepository users;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public EnrollmentService(
            EnrollmentRepository enrollments, CourseRepository courses, UserRepository users,
            TransactionTemplate transactions, Clock clock
    ) {
        this.enrollments = enrollments;
        this.courses = courses;
        this.users = users;
        this.transactions = transactions;
        this.clock = clock;
    }

    public EnrollmentResponse enroll(@NotNull @Positive Long courseId, @NotNull @Positive Long studentId) {
        try {
            return transactions.execute(status -> {
                var course = courses.findById(courseId).orElseThrow(() -> new NotFoundException(COURSE_NOT_FOUND));
                var student = users.findForUpdateById(studentId).orElseThrow(() -> new NotFoundException(USER_NOT_FOUND));
                if (student.getRole() != UserRole.STUDENT) {
                    throw new ConflictException("На курс можно записать только студента");
                }
                if (enrollments.existsByCourse_IdAndStudent_Id(courseId, studentId)) {
                    throw new ConflictException(ALREADY_ENROLLED);
                }

                var enrollment = new Enrollment(student, course, LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC), EnrollmentStatus.ACTIVE);
                return EnrollmentResponse.from(enrollments.save(enrollment));
            });
        } catch (DataIntegrityViolationException exception) {
            if (enrollments.existsByCourse_IdAndStudent_Id(courseId, studentId)) {
                throw new ConflictException(ALREADY_ENROLLED, exception);
            }
            if (!courses.existsById(courseId)) {
                throw new NotFoundException(COURSE_NOT_FOUND);
            }
            throw exception;
        }
    }

    @Transactional
    public EnrollmentResponse setEnrollmentStatus(
            @NotNull @Positive Long courseId, @NotNull @Positive Long studentId, @NotNull EnrollmentStatus status
    ) {
        Enrollment enrollment = lockEnrollment(courseId, studentId);
        enrollment.changeStatus(status);
        return EnrollmentResponse.from(enrollment);
    }

    @Transactional
    public void unenroll(@NotNull @Positive Long courseId, @NotNull @Positive Long studentId) {
        enrollments.delete(lockEnrollment(courseId, studentId));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listStudents(@NotNull @Positive Long courseId) {
        if (!courses.existsById(courseId)) {
            throw new NotFoundException(COURSE_NOT_FOUND);
        }
        return enrollments.findStudentsByCourseId(courseId);
    }

    @Transactional(readOnly = true)
    public List<CourseSummary> listStudentCourses(@NotNull @Positive Long studentId) {
        if (!users.existsById(studentId)) {
            throw new NotFoundException(USER_NOT_FOUND);
        }
        return enrollments.findCoursesByStudentId(studentId).stream()
                .map(CourseSummary::from)
                .toList();
    }

    private Enrollment lockEnrollment(Long courseId, Long studentId) {
        return enrollments.findForUpdateByCourseIdAndStudentId(courseId, studentId)
                .orElseThrow(() -> new NotFoundException("Запись студента на курс не найдена"));
    }
}
