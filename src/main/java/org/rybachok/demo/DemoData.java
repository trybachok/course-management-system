package org.rybachok.demo;

import org.rybachok.dto.AssignmentInput;
import org.rybachok.dto.AttemptInput;
import org.rybachok.dto.AttemptInput.Selection;
import org.rybachok.dto.CatalogInput;
import org.rybachok.dto.CourseInput;
import org.rybachok.dto.GradeInput;
import org.rybachok.dto.LessonInput;
import org.rybachok.dto.ModuleInput;
import org.rybachok.dto.QuizInput;
import org.rybachok.dto.QuizInput.AnswerOptionInput;
import org.rybachok.dto.QuizInput.QuestionInput;
import org.rybachok.dto.SubmissionInput;
import org.rybachok.dto.UserInput;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.QuestionType;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.UserRepository;
import org.rybachok.service.AssignmentService;
import org.rybachok.service.CatalogService;
import org.rybachok.service.ContentService;
import org.rybachok.service.CourseService;
import org.rybachok.service.EnrollmentService;
import org.rybachok.service.QuizService;
import org.rybachok.service.UserService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Component
@Profile("demo")
public class DemoData implements ApplicationRunner {
    private static final String TEACHER_EMAIL = "demo.teacher@example.org";

    private final UserRepository userRepository;
    private final UserService users;
    private final CatalogService catalog;
    private final CourseService courses;
    private final ContentService content;
    private final EnrollmentService enrollments;
    private final AssignmentService assignments;
    private final QuizService quizzes;
    private final Clock clock;

    public DemoData(
            UserRepository userRepository, UserService users, CatalogService catalog, CourseService courses,
            ContentService content, EnrollmentService enrollments, AssignmentService assignments,
            QuizService quizzes, Clock clock
    ) {
        this.userRepository = userRepository;
        this.users = users;
        this.catalog = catalog;
        this.courses = courses;
        this.content = content;
        this.enrollments = enrollments;
        this.assignments = assignments;
        this.quizzes = quizzes;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        if (userRepository.existsByEmail(TEACHER_EMAIL)) {
            return;
        }

        long teacher = users.create(new UserInput("Анна Петрова", TEACHER_EMAIL, UserRole.TEACHER)).id();
        long activeStudent = users.create(new UserInput(
                "Иван Орлов", "demo.active@example.org", UserRole.STUDENT)).id();
        long completedStudent = users.create(new UserInput(
                "Мария Соколова", "demo.completed@example.org", UserRole.STUDENT)).id();
        long category = catalog.createCategory(new CatalogInput("Демо · Программирование")).id();
        long tag = catalog.createTag(new CatalogInput("Демо · Java")).id();

        LocalDate today = LocalDate.now(clock);
        long course = courses.create(new CourseInput("Основы Java", "Классы и коллекции",
                category, teacher, "2 недели", today, List.of(tag))).id();
        long firstModule = content.createModule(course, new ModuleInput("Классы", null, 1)).id();
        long secondModule = content.createModule(course, new ModuleInput("Коллекции", null, 2)).id();
        long lesson = content.createLesson(firstModule, new LessonInput(
                "Первый класс", "Объявите класс с одним методом.", null)).id();
        content.createLesson(secondModule, new LessonInput(
                "Списки и множества", "Сравните List, Set и Map.", null));

        enrollments.enroll(course, activeStudent);
        enrollments.enroll(course, completedStudent);
        createGradedAssignment(lesson, teacher, completedStudent, today);
        createQuizWithResult(secondModule, completedStudent);
        enrollments.setEnrollmentStatus(course, completedStudent, EnrollmentStatus.COMPLETED);
    }

    private void createGradedAssignment(long lesson, long teacher, long student, LocalDate today) {
        long assignment = assignments.createAssignment(lesson, new AssignmentInput(
                "Создайте класс", "Реализуйте класс с одним методом.", today.plusYears(1), 10)).id();
        long submission = assignments.submitWork(assignment,
                new SubmissionInput(student, "class Example { void run() {} }")).id();
        assignments.gradeSubmission(submission, new GradeInput(teacher, 8, "Метод реализован. Добавьте пример вызова."));
    }

    private void createQuizWithResult(long module, long student) {
        var quiz = quizzes.createQuiz(module, new QuizInput("Основы Java", 10, List.of(
                new QuestionInput("Как объявить класс?", QuestionType.SINGLE_CHOICE, List.of(
                        new AnswerOptionInput("class", true), new AnswerOptionInput("package", false))),
                new QuestionInput("Какие интерфейсы расширяют Collection?", QuestionType.MULTIPLE_CHOICE, List.of(
                        new AnswerOptionInput("List", true), new AnswerOptionInput("Set", true),
                        new AnswerOptionInput("Map", false))))));
        var first = quiz.questions().getFirst();
        var second = quiz.questions().getLast();
        quizzes.takeQuiz(quiz.id(), new AttemptInput(student, List.of(
                new Selection(first.id(), List.of(first.options().getFirst().id())),
                new Selection(second.id(), List.of(second.options().get(0).id(), second.options().get(1).id())))));
    }
}
