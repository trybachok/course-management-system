package org.rybachok.service;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.rybachok.dto.CourseDetail;
import org.rybachok.dto.CourseInput;
import org.rybachok.dto.CourseSummary;
import org.rybachok.dto.LessonResponse;
import org.rybachok.dto.ModuleDetail;
import org.rybachok.entity.Course;
import org.rybachok.entity.CourseModule;
import org.rybachok.entity.Tag;
import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.rybachok.repository.CategoryRepository;
import org.rybachok.repository.CourseModuleRepository;
import org.rybachok.repository.CourseRepository;
import org.rybachok.repository.LessonRepository;
import org.rybachok.repository.TagRepository;
import org.rybachok.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Validated
public class CourseService {
    private static final String COURSE_NOT_FOUND = "Курс не найден";
    private static final String COURSE_HAS_HISTORY = "Курс связан с учебной историей";

    private final CourseRepository courses;
    private final CategoryRepository categories;
    private final TagRepository tags;
    private final UserRepository users;
    private final CourseModuleRepository modules;
    private final LessonRepository lessons;
    private final TransactionTemplate transactions;

    public CourseService(
            CourseRepository courses, CategoryRepository categories, TagRepository tags, UserRepository users,
            CourseModuleRepository modules, LessonRepository lessons, TransactionTemplate transactions
    ) {
        this.courses = courses;
        this.categories = categories;
        this.tags = tags;
        this.users = users;
        this.modules = modules;
        this.lessons = lessons;
        this.transactions = transactions;
    }

    @Transactional
    public CourseSummary create(@Valid @NotNull CourseInput input) {
        var teacher = requireTeacher(input.teacherId());
        var category = categories.findById(input.categoryId())
                .orElseThrow(() -> new NotFoundException("Категория не найдена"));
        var selectedTags = requireTags(input.tagIds());

        var course = new Course(input.title(), input.description(), input.duration(), input.startDate(), teacher, category);
        course.replaceTags(selectedTags);
        return CourseSummary.from(courses.save(course));
    }

    @Transactional(readOnly = true)
    public List<CourseSummary> list(@Positive Long categoryId, @Positive Long tagId) {
        return courses.findSummaries(categoryId, tagId);
    }

    @Transactional(readOnly = true)
    public CourseDetail get(@NotNull @Positive Long id) {
        Course course = courses.findWithTagsById(id)
                .orElseThrow(() -> new NotFoundException(COURSE_NOT_FOUND));
        CourseSummary summary = CourseSummary.from(course);
        var courseModules = modules.findByCourse_IdOrderByOrderIndexAsc(id);
        if (courseModules.isEmpty()) {
            return new CourseDetail(summary, List.of());
        }

        var moduleIds = courseModules.stream().map(CourseModule::getId).toList();
        var lessonsByModule = lessons.findByModule_IdInOrderByIdAsc(moduleIds).stream()
                .map(LessonResponse::from)
                .collect(Collectors.groupingBy(LessonResponse::moduleId));
        var moduleDetails = courseModules.stream()
                .map(module -> new ModuleDetail(module.getId(), module.getTitle(), module.getDescription(),
                        module.getOrderIndex(), id, lessonsByModule.getOrDefault(module.getId(), List.of())))
                .toList();
        return new CourseDetail(summary, moduleDetails);
    }

    @Transactional
    public CourseSummary update(@NotNull @Positive Long id, @Valid @NotNull CourseInput input) {
        Course course = lockCourse(id);
        var teacher = requireTeacher(input.teacherId());
        var category = categories.findById(input.categoryId())
                .orElseThrow(() -> new NotFoundException("Категория не найдена"));
        var selectedTags = requireTags(input.tagIds());

        course.update(input.title(), input.description(), input.duration(), input.startDate(), teacher, category);
        course.replaceTags(selectedTags);
        return CourseSummary.from(course);
    }

    public void delete(@NotNull @Positive Long id) {
        try {
            transactions.executeWithoutResult(status -> {
                Course course = lockCourse(id);
                if (courses.existsLearningHistory(id)) {
                    throw new ConflictException(COURSE_HAS_HISTORY);
                }
                courses.delete(course);
            });
        } catch (DataIntegrityViolationException exception) {
            if (courses.existsLearningHistory(id)) {
                throw new ConflictException(COURSE_HAS_HISTORY, exception);
            }
            throw exception;
        }
    }

    private Course lockCourse(Long id) {
        return courses.findForUpdateById(id).orElseThrow(() -> new NotFoundException(COURSE_NOT_FOUND));
    }

    private User requireTeacher(Long id) {
        User candidate = users.findForUpdateById(id)
                .orElseThrow(() -> new NotFoundException("Преподаватель не найден"));
        if (candidate.getRole() != UserRole.TEACHER) {
            throw new ConflictException("Курс можно назначить только преподавателю");
        }
        return candidate;
    }

    private List<Tag> requireTags(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        List<Tag> selected = tags.findAllById(ids);
        if (selected.size() != ids.size()) {
            throw new NotFoundException("Один или несколько тегов не найдены");
        }
        return selected;
    }
}
