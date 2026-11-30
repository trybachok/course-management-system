package org.rybachok;

import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.rybachok.dto.CourseSummary;
import org.rybachok.dto.UserResponse;
import org.rybachok.entity.Assignment;
import org.rybachok.entity.Category;
import org.rybachok.entity.Course;
import org.rybachok.entity.CourseModule;
import org.rybachok.entity.Enrollment;
import org.rybachok.entity.EnrollmentStatus;
import org.rybachok.entity.Tag;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.AssignmentRepository;
import org.rybachok.repository.CourseModuleRepository;
import org.rybachok.repository.CourseRepository;
import org.rybachok.repository.EnrollmentRepository;
import org.rybachok.repository.LessonRepository;
import org.rybachok.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:repository-queries;MODE=PostgreSQL;DATABASE_TO_UPPER=false}",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class RepositoryQueriesTest {
    @Autowired
    private EntityManager entities;

    @Autowired
    private CourseRepository courses;

    @Autowired
    private CourseModuleRepository modules;

    @Autowired
    private LessonRepository lessons;

    @Autowired
    private EnrollmentRepository enrollments;

    @Autowired
    private AssignmentRepository assignments;

    @Autowired
    private UserRepository users;

    @Test
    void loadsAllLessonsWithOneQueryForTwoAndThreeModules() {
        var teacher = teacher();
        var category = new Category("Программирование");
        entities.persist(category);

        var course = new Course("Java", null, null, null, teacher, category);
        course.addModule("Продолжение", 2, null).addLesson("Коллекции", "Урок", null);
        course.addModule("Введение", 1, null).addLesson("Классы", "Урок", null);
        Long courseId = courses.saveAndFlush(course).getId();

        assertLessonQueryCount(courseId, 2);

        Course saved = courses.findById(courseId).orElseThrow();
        saved.addModule("Дополнение", 3, null).addLesson("Потоки", "Урок", null);
        entities.flush();

        assertLessonQueryCount(courseId, 3);

        var replacement = new User("Другой преподаватель", "repo-replacement@example.org", UserRole.TEACHER);
        entities.persist(replacement);
        var current = courses.findById(courseId).orElseThrow();
        current.update("Java", "Новое описание", null, null, replacement, current.getCategory());
        entities.flush();
        entities.clear();
        var reloaded = courses.findById(courseId).orElseThrow();
        assertThat(reloaded.getDescription()).isEqualTo("Новое описание");
        assertThat(reloaded.getTeacher().getId()).isEqualTo(replacement.getId());
    }

    @Test
    void filtersCourseSummariesAndFindsEnrollmentData() {
        var teacher = teacher();
        var student = new User("Студент", "repository-student@example.org", UserRole.STUDENT);
        var unassignedUser = new User("Пользователь", "repository-unassigned@example.org", UserRole.STUDENT);
        var category = new Category("Программирование");
        var otherCategory = new Category("Математика");
        var tag = new Tag("Backend");
        var otherTag = new Tag("Java");
        entities.persist(student);
        entities.persist(unassignedUser);
        entities.persist(category);
        entities.persist(otherCategory);
        entities.persist(tag);
        entities.persist(otherTag);

        var date = LocalDate.of(2030, 1, 1);
        var course = new Course("Java", null, null, null, teacher, category);
        course.addTag(tag);
        course.addTag(otherTag);
        var lesson = course.addModule("Введение", 1, null).addLesson("Классы", "Урок", null);
        var assignment = lesson.addAssignment("Модель", "Создать класс", date, 10);
        courses.save(course);

        var wrongCategory = new Course("Формулы", null, null, null, teacher, otherCategory);
        wrongCategory.addTag(tag);
        courses.save(wrongCategory);
        var untagged = new Course("Архитектура", null, null, null, teacher, category);
        courses.save(untagged);
        enrollments.save(new Enrollment(student, course, date, EnrollmentStatus.ACTIVE));
        entities.flush();
        entities.clear();

        assertThat(courses.findSummaries(null, null)).hasSize(3);
        assertThat(courses.findSummaries(category.getId(), null)).extracting(CourseSummary::id)
                .containsExactly(course.getId(), untagged.getId());
        assertThat(courses.findSummaries(null, tag.getId())).extracting(CourseSummary::id)
                .containsExactly(course.getId(), wrongCategory.getId());
        assertThat(courses.findSummaries(category.getId(), tag.getId())).singleElement().satisfies(summary -> {
            assertThat(summary.id()).isEqualTo(course.getId());
            assertThat(summary.teacherId()).isEqualTo(teacher.getId());
            assertThat(summary.tagIds()).containsExactlyInAnyOrder(tag.getId(), otherTag.getId());
        });
        assertThat(courses.findSummaries(otherCategory.getId(), otherTag.getId())).isEmpty();

        assertThat(enrollments.findByCourse_IdAndStudent_Id(course.getId(), student.getId())).isPresent();
        assertThat(enrollments.findStudentsByCourseId(course.getId())).extracting(UserResponse::id)
                .containsExactly(student.getId());
        assertThat(enrollments.findCoursesByStudentId(student.getId())).extracting(Course::getId)
                .containsExactly(course.getId());
        assertThat(assignments.findByEnrolledStudentId(student.getId())).extracting(Assignment::getId)
                .containsExactly(assignment.getId());
        assertThat(assignments.findByEnrolledStudentId(unassignedUser.getId())).isEmpty();
        assertThat(users.existsRoleUsage(teacher.getId())).isTrue();
        assertThat(users.existsRoleUsage(student.getId())).isTrue();
        assertThat(users.existsRoleUsage(unassignedUser.getId())).isFalse();
    }

    private User teacher() {
        var teacher = new User("Преподаватель", "repository-teacher@example.org", UserRole.TEACHER);
        entities.persist(teacher);
        return teacher;
    }

    private void assertLessonQueryCount(Long courseId, int moduleCount) {
        entities.clear();
        var statistics = entities.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        long beforeDetail = statistics.getPrepareStatementCount();
        var course = courses.findWithTagsById(courseId).orElseThrow();
        var persistence = entities.getEntityManagerFactory().getPersistenceUnitUtil();
        assertThat(persistence.isLoaded(course, "tags")).isTrue();
        assertThat(persistence.isLoaded(course, "modules")).isFalse();

        var courseModules = modules.findByCourse_IdOrderByOrderIndexAsc(courseId);
        assertThat(courseModules).hasSize(moduleCount).extracting(CourseModule::getOrderIndex).isSorted();
        var moduleIds = courseModules.stream().map(CourseModule::getId).toList();

        long before = statistics.getPrepareStatementCount();
        var courseLessons = lessons.findByModule_IdInOrderByIdAsc(moduleIds);
        assertThat(courseLessons).hasSize(moduleCount).extracting(lesson -> lesson.getModule().getId())
                .containsExactlyInAnyOrderElementsOf(moduleIds);
        assertThat(statistics.getPrepareStatementCount() - before).isEqualTo(1);
        assertThat(statistics.getPrepareStatementCount() - beforeDetail).isEqualTo(3);
    }
}
