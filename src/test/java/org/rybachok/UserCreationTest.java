package org.rybachok;

import org.junit.jupiter.api.Test;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@CleanDatabase
class UserCreationTest {
    @Autowired
    MockMvc http;

    @MockitoSpyBean
    UserRepository users;

    @Test
    void createsAndPersistsUser() throws Exception {
        http.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"  Student  ","email":"  Student@example.org  ","role":"STUDENT"}
                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Student"))
                .andExpect(jsonPath("$.email").value("student@example.org"));

        var persisted = users.findByEmail("student@example.org").orElseThrow();
        assertThat(persisted.getName()).isEqualTo("Student");
        assertThat(persisted.getRole()).isEqualTo(UserRole.STUDENT);
    }

    @Test
    void rejectsInvalidEmail() throws Exception {
        http.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Student","email":"invalid","role":"STUDENT"}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.violations[0].field").value("email"));

        assertThat(users.findByEmail("invalid")).isEmpty();
    }

    @Test
    void rejectsDuplicateNormalizedEmail() throws Exception {
        http.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"First","email":"unique@example.org","role":"STUDENT"}
                """))
                .andExpect(status().isCreated());

        http.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Second","email":" UNIQUE@example.org ","role":"TEACHER"}
                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        assertThat(users.findByEmail("unique@example.org").orElseThrow().getName()).isEqualTo("First");
    }

    @Test
    void createsOnlyOneUserWhenBothRequestsSeeAnAvailableEmail() throws Exception {
        String email = "concurrent@example.org";
        var checks = new AtomicInteger();
        var initialChecks = new CyclicBarrier(2);
        doAnswer(invocation -> {
            boolean exists = users.findByEmail(email).isPresent();
            if (checks.incrementAndGet() <= 2) {
                assertThat(exists).isFalse();
                initialChecks.await(5, TimeUnit.SECONDS);
            }
            return exists;
        }).when(users).existsByEmail(email);

        Callable<Integer> create = () -> http.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Student","email":"concurrent@example.org","role":"STUDENT"}
                                """))
                .andReturn().getResponse().getStatus();

        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(create);
            var second = executor.submit(create);
            assertThat(new Integer[]{first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.shutdownNow();
        }

        assertThat(checks.get()).isEqualTo(3);
        assertThat(users.findByEmail(email)).isPresent();
    }
}
