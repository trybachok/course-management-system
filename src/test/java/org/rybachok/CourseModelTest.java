package org.rybachok;

import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.hibernate.LazyInitializationException;
import org.junit.jupiter.api.Test;
import org.rybachok.entity.Assignment;
import org.rybachok.entity.Category;
import org.rybachok.entity.Course;
import org.rybachok.entity.CourseModule;
import org.rybachok.entity.Lesson;
import org.rybachok.entity.QuestionType;
import org.rybachok.entity.Tag;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.CourseRepository;
import org.rybachok.service.CourseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:course-model;MODE=PostgreSQL;DATABASE_TO_UPPER=false}"
})
@ActiveProfiles("test")
@CleanDatabase
class CourseModelTest {
    @Autowired
    private EntityManager entities;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private DataSource dataSource;

    @Autowired private CourseRepository courses;
    @Autowired private CourseService courseService;

    @Test
    void createsEntityTablesAndEnforcesRelationships() throws SQLException {
        var expectedTables = Set.of(
                "users", "categories", "tags", "profiles", "courses", "course_modules", "lessons", "enrollments",
                "assignments", "submissions", "quizzes", "questions", "answer_options", "quiz_submissions",
                "course_reviews", "course_tag"
        );
        try (var connection = dataSource.getConnection()) {
            var metadata = connection.getMetaData();
            var catalog = connection.getCatalog();
            var schema = connection.getSchema();
            var tables = new HashSet<String>();
            try (var rows = metadata.getTables(catalog, schema, "%", new String[]{"TABLE"})) {
                while (rows.next()) {
                    tables.add(rows.getString("TABLE_NAME"));
                }
            }
            assertThat(tables).containsExactlyInAnyOrderElementsOf(expectedTables);

            for (String table : tables) {
                var primaryKey = new HashSet<String>();
                try (var rows = metadata.getPrimaryKeys(catalog, schema, table)) {
                    while (rows.next()) {
                        primaryKey.add(rows.getString("COLUMN_NAME"));
                    }
                }
                assertThat(primaryKey).as("primary key of %s", table)
                        .isEqualTo(table.equals("course_tag") ? Set.of("course_id", "tag_id") : Set.of("id"));
            }

            var foreignKeys = new HashSet<String>();
            for (String table : tables) {
                try (var rows = metadata.getImportedKeys(catalog, schema, table)) {
                    while (rows.next()) {
                        foreignKeys.add(table + "." + rows.getString("FKCOLUMN_NAME")
                                + "->" + rows.getString("PKTABLE_NAME"));
                    }
                }
            }
            assertThat(foreignKeys).containsExactlyInAnyOrder(
                    "profiles.user_id->users", "courses.teacher_id->users", "courses.category_id->categories",
                    "course_tag.course_id->courses", "course_tag.tag_id->tags", "course_modules.course_id->courses",
                    "lessons.module_id->course_modules", "enrollments.user_id->users", "enrollments.course_id->courses",
                    "assignments.lesson_id->lessons", "submissions.student_id->users",
                    "submissions.assignment_id->assignments", "quizzes.module_id->course_modules",
                    "questions.quiz_id->quizzes", "answer_options.question_id->questions",
                    "quiz_submissions.quiz_id->quizzes", "quiz_submissions.student_id->users",
                    "course_reviews.course_id->courses", "course_reviews.student_id->users"
            );

            var uniqueColumns = new HashSet<String>();
            for (String table : tables) {
                var columnsByIndex = new HashMap<String, Set<String>>();
                try (var rows = metadata.getIndexInfo(catalog, schema, table, true, false)) {
                    while (rows.next()) {
                        String column = rows.getString("COLUMN_NAME");
                        if (column != null) {
                            columnsByIndex.computeIfAbsent(rows.getString("INDEX_NAME"), name -> new HashSet<>())
                                    .add(column);
                        }
                    }
                }
                for (var columns : columnsByIndex.values()) {
                    uniqueColumns.add(table + "." + String.join(",", columns.stream().sorted().toList()));
                }
            }
            assertThat(uniqueColumns).contains(
                    "users.email", "categories.name", "tags.name", "profiles.user_id", "quizzes.module_id",
                    "course_tag.course_id,tag_id", "course_modules.course_id,order_index",
                    "enrollments.course_id,user_id", "submissions.assignment_id,student_id",
                    "course_reviews.course_id,student_id"
            );
        }
    }

    @Test
    void persistsCourseGraphAndLoadsModulesInAnotherTransaction() {
        Long courseId = transactions.execute(status -> {
            var teacher = new User("Преподаватель", "model-teacher@example.org", UserRole.TEACHER);
            teacher.createProfile("Биография", null);
            var category = new Category("Программирование");
            var tag = new Tag("Java");
            entities.persist(teacher);
            entities.persist(category);

            var course = new Course("Java", null, null, null, teacher, category);
            course.addTag(tag);
            entities.persist(tag);
            course.addTag(tag);
            assertThat(course.getTags()).containsExactly(tag);

            course.addModule("Продолжение", 2, null);
            var module = course.addModule("Введение", 1, null);
            var lesson = module.addLesson("JPA", "Модель данных", null);
            lesson.addAssignment("Упражнение", "Создать сущность", LocalDate.of(2030, 1, 1), 10);
            var quiz = module.createQuiz("Основы JPA", null);
            var question = quiz.addQuestion("Что обозначает Entity?", QuestionType.SINGLE_CHOICE);
            question.addOption("Сущность", true);

            entities.persist(course);
            return course.getId();
        });

        transactions.executeWithoutResult(status -> {
            var course = entities.find(Course.class, courseId);
            var persistence = entities.getEntityManagerFactory().getPersistenceUnitUtil();
            assertThat(persistence.isLoaded(course, "modules")).isFalse();
            assertThat(course.getModules()).extracting(CourseModule::getOrderIndex).containsExactly(1, 2);
            assertThat(persistence.isLoaded(course, "modules")).isTrue();
            var module = course.getModules().getFirst();
            assertThat(module.getCourse()).isSameAs(course);
            assertThat(module.getLessons()).extracting(Lesson::getTitle).containsExactly("JPA");
            assertThat(module.getLessons().getFirst().getAssignments())
                    .extracting(Assignment::getMaxScore).containsExactly(10);
            assertThat(module.getQuiz().getQuestions().getFirst().getOptions().getFirst().isCorrect()).isTrue();
            assertThat(course.getTeacher().getProfile().getBio()).isEqualTo("Биография");
            assertThat(course.getTags()).extracting(Tag::getName).containsExactly("Java");
        });

        var detached = transactions.execute(status -> {
            var course = courses.findById(courseId).orElseThrow();
            assertThat(Hibernate.isInitialized(ReflectionTestUtils.getField(course, "modules"))).isFalse();
            return course;
        });
        assertThatThrownBy(() -> detached.getModules().size()).isInstanceOf(LazyInitializationException.class);
        var detail = courseService.get(courseId);
        assertThat(detail.modules().getFirst().lessons()).hasSize(1);
        assertThat(detail.modules().getFirst().lessons().getFirst().title()).isEqualTo("JPA");
    }
}
