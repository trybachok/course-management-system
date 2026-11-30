package org.rybachok;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rybachok.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:http-contract;MODE=PostgreSQL;DATABASE_TO_UPPER=false}"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@CleanDatabase
class HttpContractTest {
    @Autowired private MockMvc http;
    @Autowired private ObjectMapper json;
    @MockitoSpyBean private UserService users;
    @MockitoBean private Clock clock;

    @BeforeEach
    void setTime() {
        when(clock.instant()).thenReturn(Instant.parse("2030-01-01T23:59:59.999999Z"));
    }

    @Test
    void managesUsersProfilesCatalogCoursesModulesAndLessons() throws Exception {
        long teacher = user("catalog-teacher", "TEACHER");
        long spare = user("spare", "STUDENT");
        assertThat(get("/users").size()).isGreaterThanOrEqualTo(2);
        assertThat(get("/users/" + spare).path("role").asText()).isEqualTo("STUDENT");
        assertThat(put("/users/" + spare, Map.of("name", "Новое имя", "email", "spare@example.org", "role", "ADMIN"))
                .path("role").asText()).isEqualTo("ADMIN");

        String profileUrl = "/users/" + spare + "/profile";
        JsonNode profile = create(profileUrl, Map.of());
        assertThat(profile.has("bio")).isFalse();
        error(HttpMethod.POST, profileUrl, Map.of(), 409);
        assertThat(get(profileUrl)).isEqualTo(profile);
        assertThat(put(profileUrl, Map.of("bio", "О себе", "avatarUrl", "https://example.org/avatar"))
                .path("bio").asText()).isEqualTo("О себе");
        remove(profileUrl);
        remove("/users/" + spare);
        error(HttpMethod.GET, "/users/" + spare, null, 404);

        long category = create("/categories", Map.of("name", "Разработка")).path("id").asLong();
        long tag = create("/tags", Map.of("name", "Java")).path("id").asLong();
        assertThat(get("/categories").isArray()).isTrue();
        assertThat(get("/tags").isArray()).isTrue();
        assertThat(get("/categories/" + category).path("name").asText()).isEqualTo("Разработка");
        assertThat(get("/tags/" + tag).path("name").asText()).isEqualTo("Java");
        put("/categories/" + category, Map.of("name", "Backend"));
        put("/tags/" + tag, Map.of("name", "JPA"));

        long course = create("/courses", courseBody(teacher, category, List.of(tag))).path("id").asLong();
        error(HttpMethod.DELETE, "/categories/" + category, null, 409);
        String courseUrl = "/courses/" + course;
        assertThat(get("/courses?categoryId=" + category + "&tagId=" + tag).get(0).path("id").asLong())
                .isEqualTo(course);
        assertThat(get(courseUrl).path("modules").isEmpty()).isTrue();
        assertThat(put(courseUrl, courseBody(teacher, category, List.of())).path("tagIds").isEmpty()).isTrue();

        long second = create(courseUrl + "/modules", Map.of("title", "Второй", "orderIndex", 2)).path("id").asLong();
        long first = create(courseUrl + "/modules", Map.of("title", "Первый", "orderIndex", 1)).path("id").asLong();
        error(HttpMethod.POST, courseUrl + "/modules", Map.of("title", "Повтор", "orderIndex", 1), 409);
        long secondCourse = create("/courses", courseBody(teacher, category, List.of())).path("id").asLong();
        create("/courses/" + secondCourse + "/modules", Map.of("title", "Своя позиция", "orderIndex", 1));
        remove("/courses/" + secondCourse);
        assertThat(get(courseUrl + "/modules").get(0).path("id").asLong()).isEqualTo(first);
        assertThat(get("/modules/" + second).path("title").asText()).isEqualTo("Второй");
        put("/modules/" + second, Map.of("title", "Продолжение", "orderIndex", 2));
        String moduleUrl = "/modules/" + first;
        long lesson = create(moduleUrl + "/lessons", Map.of("title", "Урок", "content", "Текст")).path("id").asLong();
        assertThat(get(moduleUrl + "/lessons").get(0).path("id").asLong()).isEqualTo(lesson);
        assertThat(get("/lessons/" + lesson).path("content").asText()).isEqualTo("Текст");
        put("/lessons/" + lesson, Map.of("title", "Урок", "content", "Новый текст"));
        assertThat(get(courseUrl).path("modules").get(0).path("lessons").get(0).path("content").asText())
                .isEqualTo("Новый текст");
        remove("/lessons/" + lesson);
        remove("/modules/" + second);
        error(HttpMethod.GET, "/modules/" + second + "/lessons", null, 404);
        remove(courseUrl);
        remove("/categories/" + category);
        remove("/tags/" + tag);
    }

    @Test
    void completesLearningFlowAndReadsResultsOnBothSides() throws Exception {
        var fixture = learningFixture("flow");
        long student = user("flow-student", "STUDENT");
        String course = "/courses/" + fixture.course();
        String byStudent = "/users/" + student;
        String enrollment = course + "/enrollments/" + student;
        error(HttpMethod.POST, course + "/enrollments", Map.of("studentId", fixture.teacher()), 409);
        var active = create(course + "/enrollments", Map.of("studentId", student));
        assertThat(active.path("status").asText()).isEqualTo("ACTIVE");
        assertThat(active.path("enrollDate").asText()).isEqualTo("2030-01-01");
        error(HttpMethod.POST, course + "/reviews", Map.of("studentId", student, "rating", 5), 409);
        assertThat(get(course + "/students").get(0).path("id").asLong()).isEqualTo(student);
        assertThat(get(byStudent + "/courses").get(0).path("id").asLong()).isEqualTo(fixture.course());

        String assignmentsUrl = "/lessons/" + fixture.lesson() + "/assignments";
        var assignmentBody = Map.of("title", "Задание", "description", "Условие", "dueDate", "2099-01-01", "maxScore", 10);
        long assignment = create(assignmentsUrl, assignmentBody).path("id").asLong();
        long extra = create(assignmentsUrl, assignmentBody).path("id").asLong();
        remove("/assignments/" + extra);
        String assignmentUrl = "/assignments/" + assignment;
        assertThat(get(assignmentUrl).path("id").asLong()).isEqualTo(assignment);
        assertThat(get(assignmentsUrl).get(0).path("id").asLong()).isEqualTo(assignment);
        assertThat(get(byStudent + "/assignments").get(0).path("id").asLong()).isEqualTo(assignment);
        put(assignmentUrl, assignmentBody);
        var work = create(assignmentUrl + "/submissions", Map.of("studentId", student, "content", "Решение"));
        assertThat(work.get("score").isNull()).isTrue();
        assertThat(work.get("feedback").isNull()).isTrue();
        String grade = "/submissions/" + work.path("id").asLong() + "/grade";
        send(HttpMethod.PUT, grade, Map.of("teacherId", fixture.teacher(), "score", 11))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        assertThat(put(grade, Map.of("teacherId", fixture.teacher(), "score", 0)).path("score").asInt()).isZero();
        assertThat(get(assignmentUrl + "/submissions").get(0).path("score").asInt()).isZero();
        assertThat(get(byStudent + "/submissions").get(0).path("score").asInt()).isZero();

        String moduleQuiz = "/modules/" + fixture.module() + "/quiz";
        create(moduleQuiz, quizBody());
        remove(moduleQuiz);
        create(moduleQuiz, quizBody());
        put(moduleQuiz, quizBody());
        var quiz = get(moduleQuiz);
        var question = quiz.path("questions").get(0);
        assertThat(question.path("options").get(0).has("isCorrect")).isFalse();
        String results = "/quizzes/" + quiz.path("id").asLong() + "/results";
        long optionId = question.path("options").get(0).path("id").asLong();
        var attempt = create(results, Map.of("studentId", student, "answers",
                List.of(Map.of("questionId", question.path("id").asLong(), "optionIds", List.of(optionId)))));
        assertThat(attempt.path("score").asInt()).isEqualTo(1);
        assertThat(get(results).get(0)).isEqualTo(attempt);
        assertThat(get(byStudent + "/quiz-results").get(0)).isEqualTo(attempt);

        assertThat(put(enrollment, Map.of("status", "COMPLETED")).path("status").asText()).isEqualTo("COMPLETED");
        for (int rating : new int[]{0, 6}) {
            error(HttpMethod.POST, course + "/reviews", Map.of("studentId", student, "rating", rating), 400);
        }
        var review = create(course + "/reviews", Map.of("studentId", student, "rating", 5));
        error(HttpMethod.POST, course + "/reviews", Map.of("studentId", student, "rating", 5), 409);
        assertThat(get(course + "/reviews").get(0)).isEqualTo(review);
        String reviewUrl = "/reviews/" + review.path("id").asLong();
        put(reviewUrl, Map.of("rating", 4, "comment", "Полезно"));
        remove(reviewUrl);
        remove(enrollment);
        assertThat(get(course + "/students").isEmpty()).isTrue();
        assertThat(get(byStudent + "/courses").isEmpty()).isTrue();
        assertThat(get(byStudent + "/quiz-results").get(0)).isEqualTo(attempt);
    }

    @Test
    void rejectsMalformedJsonAndInvalidTypesPathsAndNestedValues() throws Exception {
        long author = user("invalid", "STUDENT");
        badJson("/users/" + author + "/profile", "{\"bio\":null}");
        badJson("/users/" + author + "/profile", "{\"avatarUrl\":\"https:///missing-host\"}");
        badJson("/users/" + author + "/profile", "{\"avatarUrl\":\"https://name@/missing-host\"}");
        badJson("/users", "{\"name\":true,\"email\":\"a@example.org\",\"role\":\"STUDENT\"}");
        badJson("/users", "{\"name\":\"А\",\"email\":\"a@example.org\",\"role\":1}");
        badJson("/users", "{\"name\":\"А\",\"email\":\"a@example.org\",\"role\":\"1\"}");
        badJson("/users", "{\"name\":\"А\",\"email\":\"a@example.org\",\"role\":\"UNKNOWN\"}");
        badJson("/users", "{\"name\":\"А\",\"email\":\"a@example.org\",\"role\":\"STUDENT\",\"extra\":1}");
        badJson("/users", "{");
        badJson("/courses/1/enrollments", "{\"studentId\":\"1\"}");
        badJson("/courses/1/enrollments", "{\"studentId\":1.5}");
        badJson("/courses", "{\"title\":\"Курс\",\"teacherId\":1,\"categoryId\":1,\"tagIds\":[],\"startDate\":[2030,1,1]}");
        badJson("/courses", "{\"title\":\"Курс\",\"teacherId\":1,\"categoryId\":1,\"tagIds\":[],\"startDate\":\"2030-02-31\"}");
        badJson("/courses/1/modules", "{\"title\":\"  \",\"orderIndex\":1}");
        badJson("/quizzes/1/results", "{\"studentId\":1,\"answers\":[{\"questionId\":1,\"optionIds\":[1]}],\"score\":5}");
        send(HttpMethod.POST, "/quizzes/1/results", Map.of(
                "studentId", 1, "answers", List.of(Map.of("questionId", 1, "optionIds", List.of(1, 1)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("answers[0].optionIds"));
        send(HttpMethod.GET, "/users/0", null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.violations[0].field").value("id"));
        send(HttpMethod.GET, "/users/not-a-number", null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.violations[0].field").value("id"));
        send(HttpMethod.GET, "/courses?tagId=0", null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.violations[0].field").value("tagId"));
        http.perform(request(HttpMethod.GET, "/api/courses").queryParam("tagId", ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.violations[0].field").value("tagId"));
        send(HttpMethod.GET, "/users/0x1", null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.violations[0].field").value("id"));
    }

    @Test
    void mapsErrorsAndPreservesRoutingStatusAndHeaders() throws Exception {
        user("duplicate", "STUDENT");
        send(HttpMethod.POST, "/users", userBody("duplicate", "STUDENT"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
        send(HttpMethod.GET, "/courses/" + Long.MAX_VALUE + "/modules", null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        send(HttpMethod.GET, "/missing-route", null)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        http.perform(post("/api/users").contentType(MediaType.TEXT_PLAIN).content("text"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
        http.perform(patch("/api/users"))
                .andExpect(status().isMethodNotAllowed()).andExpect(header().exists("Allow"))
                .andExpect(jsonPath("$.status").value(405));

        long failedId = Long.MAX_VALUE - 1;
        doThrow(new IllegalStateException("private-db-detail")).when(users).get(failedId);
        send(HttpMethod.GET, "/users/" + failedId, null)
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.violations").isEmpty())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain("private-db-detail"));
    }

    @Test
    void concurrentEnrollmentReturnsOneCreatedAndOneConflict() throws Exception {
        var fixture = learningFixture("concurrent");
        long student = user("concurrent-student", "STUDENT");
        String course = "/courses/" + fixture.course();
        var start = new CyclicBarrier(2);
        Callable<Integer> enroll = () -> {
            start.await(5, TimeUnit.SECONDS);
            return send(HttpMethod.POST, course + "/enrollments", Map.of("studentId", student))
                    .andReturn().getResponse().getStatus();
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(enroll);
            var second = executor.submit(enroll);
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        var enrolled = get(course + "/students");
        assertThat(enrolled.size()).isEqualTo(1);
        assertThat(enrolled.get(0).path("id").asLong()).isEqualTo(student);
    }

    @Test
    void deadlineAndConcurrentSubmissionHaveObservableHttpResults() throws Exception {
        var fixture = learningFixture("deadline-race");
        long student = user("deadline-student", "STUDENT");
        long otherTeacher = user("other-grader", "TEACHER");
        String course = "/courses/" + fixture.course();
        create(course + "/enrollments", Map.of("studentId", student));
        String assignmentsUrl = "/lessons/" + fixture.lesson() + "/assignments";
        var assignment = Map.of("title", "Задание", "description", "Условие", "dueDate", "2030-01-01", "maxScore", 10);
        long assignmentId = create(assignmentsUrl, assignment).path("id").asLong();
        long expiredId = create(assignmentsUrl, assignment).path("id").asLong();
        String submissions = "/assignments/" + assignmentId + "/submissions";
        var work = Map.of("studentId", student, "content", "Решение");
        var start = new CyclicBarrier(2);
        Callable<Integer> submit = () -> {
            start.await(5, TimeUnit.SECONDS);
            return send(HttpMethod.POST, submissions, work).andReturn().getResponse().getStatus();
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(submit);
            var second = executor.submit(submit);
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        var saved = get(submissions);
        assertThat(saved.size()).isEqualTo(1);
        String grade = "/submissions/" + saved.get(0).path("id").asLong() + "/grade";
        error(HttpMethod.PUT, grade, Map.of("teacherId", otherTeacher, "score", 10), 409);
        assertThat(put(grade, Map.of("teacherId", fixture.teacher(), "score", 10)).path("score").asInt())
                .isEqualTo(10);

        when(clock.instant()).thenReturn(Instant.parse("2030-01-02T00:00:00Z"));
        error(HttpMethod.POST, "/assignments/" + expiredId + "/submissions", work, 409);
        remove(course + "/enrollments/" + student);
        error(HttpMethod.DELETE, course, null, 409);
        assertThat(get(course).path("modules").get(0).path("lessons").get(0).path("id").asLong())
                .isEqualTo(fixture.lesson());
        assertThat(get(submissions).size()).isEqualTo(1);
    }

    @Test
    void quizValidatesSelectionsAndReturnsBothScores() throws Exception {
        var fixture = learningFixture("quiz-validation");
        long student = user("quiz-validation-student", "STUDENT");
        String moduleQuiz = "/modules/" + fixture.module() + "/quiz";
        var single = Map.of("text", "Один", "type", "SINGLE_CHOICE", "options", List.of(
                Map.of("text", "Да", "isCorrect", true), Map.of("text", "Нет", "isCorrect", false)));
        var multiOptions = List.of(Map.of("text", "А", "isCorrect", true), Map.of("text", "Б", "isCorrect", true));
        var invalid = Map.of("text", "Некорректный", "type", "SINGLE_CHOICE", "options", multiOptions);
        error(HttpMethod.POST, moduleQuiz, Map.of("title", "Тест", "questions", List.of(single, invalid)), 400);
        error(HttpMethod.GET, moduleQuiz, null, 404);

        var body = Map.of("title", "Тест", "questions", List.of(single,
                Map.of("text", "Несколько", "type", "MULTIPLE_CHOICE", "options", multiOptions)));
        var quiz = create(moduleQuiz, body);
        assertThat(get(moduleQuiz)).isEqualTo(quiz);
        var first = quiz.path("questions").get(0);
        var second = quiz.path("questions").get(1);
        long firstId = first.path("id").asLong();
        long secondId = second.path("id").asLong();
        long yes = first.path("options").get(0).path("id").asLong();
        long no = first.path("options").get(1).path("id").asLong();
        long a = second.path("options").get(0).path("id").asLong();
        long b = second.path("options").get(1).path("id").asLong();
        assertThat(second.path("options").get(0).has("isCorrect")).isFalse();
        var firstAnswer = selection(firstId, yes);
        var secondAnswer = selection(secondId, b, a);
        String results = "/quizzes/" + quiz.path("id").asLong() + "/results";
        var full = Map.of("studentId", student, "answers", List.of(secondAnswer, firstAnswer));
        error(HttpMethod.POST, results, full, 409);
        create("/courses/" + fixture.course() + "/enrollments", Map.of("studentId", student));

        for (var answers : List.of(List.of(firstAnswer), List.of(firstAnswer, firstAnswer),
                List.of(selection(firstId, a), secondAnswer), List.of(selection(firstId, yes, no), secondAnswer))) {
            error(HttpMethod.POST, results, Map.of("studentId", student, "answers", answers), 400);
        }
        assertThat(get(results).isEmpty()).isTrue();
        var firstResult = create(results, full);
        var secondResult = create(results, Map.of("studentId", student, "answers", List.of(firstAnswer, selection(secondId, a))));
        assertThat(firstResult.path("score").asInt()).isEqualTo(2);
        assertThat(secondResult.path("score").asInt()).isEqualTo(1);
        assertThat(get(results)).containsExactly(firstResult, secondResult);
        assertThat(get("/users/" + student + "/quiz-results")).containsExactly(firstResult, secondResult);
        error(HttpMethod.PUT, moduleQuiz, body, 409);
    }

    private static Map<String, Object> selection(long question, Long... options) {
        return Map.of("questionId", question, "optionIds", List.of(options));
    }

    private Fixture learningFixture(String prefix) throws Exception {
        long teacher = user(prefix + "-teacher", "TEACHER");
        long category = create("/categories", Map.of("name", prefix + "-category")).path("id").asLong();
        long course = create("/courses", courseBody(teacher, category, List.of())).path("id").asLong();
        long module = create("/courses/" + course + "/modules", Map.of("title", "Модуль", "orderIndex", 1))
                .path("id").asLong();
        long lesson = create("/modules/" + module + "/lessons", Map.of("title", "Урок", "content", "Текст"))
                .path("id").asLong();
        return new Fixture(teacher, course, module, lesson);
    }

    private long user(String prefix, String role) throws Exception {
        return create("/users", userBody(prefix, role)).path("id").asLong();
    }

    private static Map<String, Object> userBody(String prefix, String role) {
        return Map.of("name", prefix, "email", prefix + "@example.org", "role", role);
    }

    private static Map<String, Object> courseBody(long teacher, long category, List<Long> tags) {
        return Map.of("title", "Курс", "teacherId", teacher, "categoryId", category, "tagIds", tags);
    }

    private static Map<String, Object> quizBody() {
        return Map.of("title", "Тест", "questions", List.of(Map.of(
                "text", "Вопрос", "type", "SINGLE_CHOICE", "options", List.of(
                        Map.of("text", "Да", "isCorrect", true), Map.of("text", "Нет", "isCorrect", false)))));
    }

    private ResultActions send(HttpMethod method, String path, Object body) throws Exception {
        var request = request(method, "/api" + path);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        }
        return http.perform(request);
    }

    private void error(HttpMethod method, String path, Object body, int expectedStatus) throws Exception {
        send(method, path, body).andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.status").value(expectedStatus))
                .andExpect(jsonPath("$.violations").isArray());
    }

    private void badJson(String path, String body) throws Exception {
        http.perform(post("/api" + path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    private JsonNode get(String path) throws Exception {
        return json.readTree(send(HttpMethod.GET, path, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode create(String path, Object body) throws Exception {
        return json.readTree(send(HttpMethod.POST, path, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode put(String path, Object body) throws Exception {
        return json.readTree(send(HttpMethod.PUT, path, body).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    private void remove(String path) throws Exception {
        send(HttpMethod.DELETE, path, null).andExpect(status().isNoContent()).andExpect(content().string(""));
    }

    private record Fixture(long teacher, long course, long module, long lesson) {
    }
}
