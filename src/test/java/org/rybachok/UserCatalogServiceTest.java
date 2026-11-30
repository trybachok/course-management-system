package org.rybachok;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.rybachok.dto.CatalogInput;
import org.rybachok.dto.ProfileInput;
import org.rybachok.dto.UserInput;
import org.rybachok.entity.Category;
import org.rybachok.entity.Course;
import org.rybachok.entity.Tag;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.ProfileRepository;
import org.rybachok.service.CatalogService;
import org.rybachok.service.ConflictException;
import org.rybachok.service.NotFoundException;
import org.rybachok.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.sql.init.mode=never",
        "spring.datasource.url=${course.model.test.jdbc-url:jdbc:h2:mem:user-catalog;MODE=PostgreSQL;DATABASE_TO_UPPER=false}"
})
@ActiveProfiles("test")
@CleanDatabase
class UserCatalogServiceTest {
    @Autowired
    private UserService users;

    @Autowired
    private CatalogService catalog;

    @Autowired
    private ProfileRepository profiles;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entities;

    @Test
    void createsListsUpdatesAndDeletesUsers() {
        var teacher = users.create(new UserInput("Преподаватель", " Teacher@example.org ", UserRole.TEACHER));
        var first = users.create(new UserInput("Первый", "first-student@example.org", UserRole.STUDENT));
        var second = users.create(new UserInput("Второй", "second-student@example.org", UserRole.STUDENT));

        assertThat(teacher.email()).isEqualTo("teacher@example.org");
        assertThat(users.list()).contains(teacher, first, second);

        var sameEmail = users.update(first.id(), new UserInput("Первый студент", "FIRST-STUDENT@example.org", UserRole.STUDENT));
        assertThat(sameEmail.email()).isEqualTo(first.email());
        assertThatThrownBy(() -> users.update(first.id(), new UserInput("Новое имя", " SECOND-STUDENT@example.org ", UserRole.ADMIN)))
                .isInstanceOf(ConflictException.class);
        assertThat(users.get(first.id())).isEqualTo(sameEmail);

        var changed = users.update(first.id(), new UserInput("Администратор", " NEW-ADMIN@example.org ", UserRole.ADMIN));
        assertThat(changed.email()).isEqualTo("new-admin@example.org");
        assertThat(changed.role()).isEqualTo(UserRole.ADMIN);
        assertThat(users.get(first.id())).isEqualTo(changed);

        users.delete(first.id());
        assertThatThrownBy(() -> users.get(first.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> users.delete(first.id())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void createsReplacesAndRemovesProfiles() {
        Long userId = users.create(new UserInput("Студент", "profile-owner@example.org", UserRole.STUDENT)).id();
        var input = new ProfileInput(" Биография ", " https://example.org/avatar.png ");
        assertThatThrownBy(() -> users.createProfile(Long.MAX_VALUE, input)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> users.getProfile(userId)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> users.updateProfile(userId, input)).isInstanceOf(NotFoundException.class);

        var created = users.createProfile(userId, input);
        assertThat(created.userId()).isEqualTo(userId);
        assertThat(created.bio()).isEqualTo("Биография");
        assertThat(created.avatarUrl()).isEqualTo("https://example.org/avatar.png");
        assertThatThrownBy(() -> users.createProfile(userId, input)).isInstanceOf(ConflictException.class);

        var replaced = users.updateProfile(userId, new ProfileInput("Новая биография", null));
        assertThat(replaced.id()).isEqualTo(created.id());
        assertThat(replaced.avatarUrl()).isNull();
        assertThat(users.getProfile(userId)).isEqualTo(replaced);

        users.deleteProfile(userId);
        assertThat(profiles.findByUser_Id(userId)).isEmpty();
        assertThatThrownBy(() -> users.deleteProfile(userId)).isInstanceOf(NotFoundException.class);

        var newProfile = users.createProfile(userId, new ProfileInput(null, null));
        users.delete(userId);
        assertThat(profiles.findById(newProfile.id())).isEmpty();
    }

    @Test
    void permitsOnlyOneProfileWhenTwoRequestsUseTheSameUser() throws Exception {
        Long userId = users.create(new UserInput("Студент", "profile-race@example.org", UserRole.STUDENT)).id();
        var start = new CyclicBarrier(2);
        Callable<Boolean> create = () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                users.createProfile(userId, new ProfileInput("Биография", null));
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
        assertThat(profiles.findByUser_Id(userId)).isPresent();
    }

    @Test
    void supportsCategoryAndTagCrudWithUniqueNames() {
        var category = catalog.createCategory(new CatalogInput(" Программирование "));
        var otherCategory = catalog.createCategory(new CatalogInput("Математика"));
        var tag = catalog.createTag(new CatalogInput(" Java "));
        var otherTag = catalog.createTag(new CatalogInput("Backend"));

        assertThat(catalog.listCategories()).contains(category, otherCategory);
        assertThat(catalog.listTags()).contains(tag, otherTag);
        assertThat(catalog.getCategory(category.id()).name()).isEqualTo("Программирование");
        assertThat(catalog.getTag(tag.id()).name()).isEqualTo("Java");

        assertThatThrownBy(() -> catalog.createCategory(new CatalogInput(" Математика ")))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> catalog.updateCategory(category.id(), new CatalogInput("Математика")))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> catalog.createTag(new CatalogInput(" Backend ")))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> catalog.updateTag(tag.id(), new CatalogInput("Backend")))
                .isInstanceOf(ConflictException.class);

        assertThat(catalog.updateCategory(category.id(), new CatalogInput("Программирование"))).isEqualTo(category);
        assertThat(catalog.updateTag(tag.id(), new CatalogInput("Java"))).isEqualTo(tag);

        var renamedCategory = catalog.updateCategory(category.id(), new CatalogInput("Разработка"));
        var renamedTag = catalog.updateTag(tag.id(), new CatalogInput("JPA"));
        assertThat(catalog.getCategory(category.id())).isEqualTo(renamedCategory);
        assertThat(catalog.getTag(tag.id())).isEqualTo(renamedTag);

        catalog.deleteCategory(category.id());
        catalog.deleteTag(tag.id());
        assertThatThrownBy(() -> catalog.getCategory(category.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> catalog.getTag(tag.id())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void protectsTeacherCategoryAndTagUsedByCourse() {
        var teacher = users.create(new UserInput("Преподаватель", "linked-teacher@example.org", UserRole.TEACHER));
        var category = catalog.createCategory(new CatalogInput("Категория курса"));
        var tag = catalog.createTag(new CatalogInput("Тег курса"));
        transactions.executeWithoutResult(status -> {
            var course = new Course("Курс", null, null, null,
                    entities.find(User.class, teacher.id()), entities.find(Category.class, category.id()));
            course.addTag(entities.find(Tag.class, tag.id()));
            entities.persist(course);
        });

        assertThatThrownBy(() -> users.update(teacher.id(), new UserInput("Студент", teacher.email(), UserRole.STUDENT)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> users.delete(teacher.id())).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> catalog.deleteCategory(category.id())).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> catalog.deleteTag(tag.id())).isInstanceOf(ConflictException.class);

        var renamedTeacher = users.update(teacher.id(), new UserInput("Автор курса", teacher.email(), UserRole.TEACHER));
        assertThat(users.get(teacher.id())).isEqualTo(renamedTeacher);
        assertThat(catalog.getCategory(category.id())).isEqualTo(category);
        assertThat(catalog.getTag(tag.id())).isEqualTo(tag);
    }
}
