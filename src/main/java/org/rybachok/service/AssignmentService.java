package org.rybachok.service;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.rybachok.dto.AssignmentInput;
import org.rybachok.dto.AssignmentResponse;
import org.rybachok.dto.GradeInput;
import org.rybachok.dto.SubmissionInput;
import org.rybachok.dto.SubmissionResponse;
import org.rybachok.entity.Assignment;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.Submission;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.AssignmentRepository;
import org.rybachok.repository.CourseRepository;
import org.rybachok.repository.EnrollmentRepository;
import org.rybachok.repository.LessonRepository;
import org.rybachok.repository.SubmissionRepository;
import org.rybachok.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Validated
public class AssignmentService {
    private static final String ASSIGNMENT_NOT_FOUND = "Задание не найдено";
    private static final String ASSIGNMENT_HAS_SUBMISSIONS = "По заданию уже есть сданные работы";
    private static final String ALREADY_SUBMITTED = "Студент уже сдал работу по этому заданию";

    private final AssignmentRepository assignments;
    private final LessonRepository lessons;
    private final CourseRepository courses;
    private final UserRepository users;
    private final EnrollmentRepository enrollments;
    private final SubmissionRepository submissions;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public AssignmentService(
            AssignmentRepository assignments, LessonRepository lessons, CourseRepository courses,
            UserRepository users, EnrollmentRepository enrollments, SubmissionRepository submissions,
            TransactionTemplate transactions, Clock clock
    ) {
        this.assignments = assignments;
        this.lessons = lessons;
        this.courses = courses;
        this.users = users;
        this.enrollments = enrollments;
        this.submissions = submissions;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Transactional
    public AssignmentResponse createAssignment(@NotNull @Positive Long lessonId, @Valid @NotNull AssignmentInput input) {
        var lesson = lessons.findForUpdateById(lessonId).orElseThrow(() -> new NotFoundException("Урок не найден"));
        var assignment = lesson.addAssignment(input.title(), input.description(), input.dueDate(), input.maxScore());
        return AssignmentResponse.from(assignments.save(assignment));
    }

    @Transactional(readOnly = true)
    public List<AssignmentResponse> listAssignments(@NotNull @Positive Long lessonId) {
        if (!lessons.existsById(lessonId)) {
            throw new NotFoundException("Урок не найден");
        }
        return assignments.findByLesson_IdOrderByIdAsc(lessonId).stream().map(AssignmentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AssignmentResponse getAssignment(@NotNull @Positive Long id) {
        return assignments.findById(id).map(AssignmentResponse::from)
                .orElseThrow(() -> new NotFoundException(ASSIGNMENT_NOT_FOUND));
    }

    @Transactional
    public AssignmentResponse updateAssignment(@NotNull @Positive Long id, @Valid @NotNull AssignmentInput input) {
        var assignment = lockAssignment(id);
        if (input.maxScore() < assignment.getMaxScore()
                && submissions.findMaxScoreByAssignmentId(id).orElse(0) > input.maxScore()) {
            throw new ConflictException("Новый максимум ниже уже выставленной оценки");
        }
        assignment.update(input.title(), input.description(), input.dueDate(), input.maxScore());
        return AssignmentResponse.from(assignment);
    }

    public void deleteAssignment(@NotNull @Positive Long id) {
        try {
            transactions.executeWithoutResult(status -> {
                var assignment = lockAssignment(id);
                if (submissions.existsByAssignment_Id(id)) {
                    throw new ConflictException(ASSIGNMENT_HAS_SUBMISSIONS);
                }
                assignment.getLesson().removeAssignment(assignment);
            });
        } catch (DataIntegrityViolationException exception) {
            if (submissions.existsByAssignment_Id(id)) {
                throw new ConflictException(ASSIGNMENT_HAS_SUBMISSIONS, exception);
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public List<AssignmentResponse> listStudentAssignments(@NotNull @Positive Long studentId) {
        requireUser(studentId);
        return assignments.findByEnrolledStudentId(studentId).stream().map(AssignmentResponse::from).toList();
    }

    public SubmissionResponse submitWork(@NotNull @Positive Long assignmentId, @Valid @NotNull SubmissionInput input) {
        Long studentId = input.studentId();
        try {
            return transactions.execute(status -> {
                var assignment = lockAssignment(assignmentId);
                var student = users.findForUpdateById(studentId)
                        .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
                if (student.getRole() != UserRole.STUDENT) {
                    throw new ConflictException("Сдать работу может только студент");
                }
                Long courseId = assignment.getLesson().getModule().getCourse().getId();
                boolean active = enrollments.findForUpdateByCourseIdAndStudentId(courseId, studentId)
                        .filter(enrollment -> enrollment.getStatus() == EnrollmentStatus.ACTIVE)
                        .isPresent();
                if (!active) {
                    throw new ConflictException("Для сдачи работы нужна активная запись на курс");
                }
                Instant submittedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
                if (isPastDeadline(submittedAt, assignment.getDueDate())) {
                    throw new ConflictException("Срок сдачи задания истёк");
                }
                if (submissions.existsByAssignment_IdAndStudent_Id(assignmentId, studentId)) {
                    throw new ConflictException(ALREADY_SUBMITTED);
                }
                return SubmissionResponse.from(submissions.save(new Submission(student, assignment, input.content(), submittedAt)));
            });
        } catch (DataIntegrityViolationException exception) {
            if (submissions.existsByAssignment_IdAndStudent_Id(assignmentId, studentId)) {
                throw new ConflictException(ALREADY_SUBMITTED, exception);
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponse> listAssignmentSubmissions(@NotNull @Positive Long assignmentId) {
        if (!assignments.existsById(assignmentId)) {
            throw new NotFoundException(ASSIGNMENT_NOT_FOUND);
        }
        return submissions.findByAssignment_IdOrderByIdAsc(assignmentId).stream().map(SubmissionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponse> listStudentSubmissions(@NotNull @Positive Long studentId) {
        requireUser(studentId);
        return submissions.findByStudent_IdOrderByIdAsc(studentId).stream().map(SubmissionResponse::from).toList();
    }

    @Transactional
    public SubmissionResponse gradeSubmission(@NotNull @Positive Long id, @Valid @NotNull GradeInput input) {
        Long assignmentId = submissions.findAssignmentIdById(id)
                .orElseThrow(() -> new NotFoundException("Работа не найдена"));
        Long courseId = assignments.findCourseIdById(assignmentId)
                .orElseThrow(() -> new NotFoundException(ASSIGNMENT_NOT_FOUND));
        var course = courses.findForUpdateById(courseId).orElseThrow(() -> new NotFoundException("Курс не найден"));
        var assignment = lockAssignment(assignmentId);
        if (!course.getTeacher().getId().equals(input.teacherId())) {
            requireUser(input.teacherId());
            throw new ConflictException("Оценить работу может только текущий преподаватель курса");
        }
        validateGrade(input.score(), assignment.getMaxScore());
        var submission = submissions.findById(id).orElseThrow(() -> new NotFoundException("Работа не найдена"));
        submission.grade(input.score(), input.feedback());
        return SubmissionResponse.from(submission);
    }

    private Assignment lockAssignment(Long id) {
        return assignments.findForUpdateById(id).orElseThrow(() -> new NotFoundException(ASSIGNMENT_NOT_FOUND));
    }

    static boolean isPastDeadline(Instant submittedAt, LocalDate dueDate) {
        return LocalDate.ofInstant(submittedAt, ZoneOffset.UTC).isAfter(dueDate);
    }

    static void validateGrade(int score, int maxScore) {
        if (score < 0 || score > maxScore) {
            throw new InvalidInputException("Оценка должна быть от 0 до " + maxScore);
        }
    }

    private void requireUser(Long id) {
        if (!users.existsById(id)) {
            throw new NotFoundException("Пользователь не найден");
        }
    }
}
