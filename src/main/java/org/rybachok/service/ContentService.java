package org.rybachok.service;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.rybachok.dto.LessonInput;
import org.rybachok.dto.LessonResponse;
import org.rybachok.dto.ModuleInput;
import org.rybachok.dto.ModuleResponse;
import org.rybachok.entity.CourseModule;
import org.rybachok.entity.Lesson;
import org.rybachok.repository.CourseModuleRepository;
import org.rybachok.repository.CourseRepository;
import org.rybachok.repository.LessonRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@Service
@Validated
public class ContentService {
    private static final String COURSE_NOT_FOUND = "Курс не найден";
    private static final String MODULE_NOT_FOUND = "Модуль не найден";
    private static final String LESSON_NOT_FOUND = "Урок не найден";
    private static final String POSITION_TAKEN = "Позиция модуля в этом курсе уже занята";
    private static final String MODULE_HAS_HISTORY = "В модуле есть сданные работы или результаты тестов";
    private static final String LESSON_HAS_HISTORY = "В уроке есть сданные работы";

    private final CourseRepository courses;
    private final CourseModuleRepository modules;
    private final LessonRepository lessons;
    private final TransactionTemplate transactions;

    public ContentService(
            CourseRepository courses, CourseModuleRepository modules, LessonRepository lessons,
            TransactionTemplate transactions
    ) {
        this.courses = courses;
        this.modules = modules;
        this.lessons = lessons;
        this.transactions = transactions;
    }

    public ModuleResponse createModule(@NotNull @Positive Long courseId, @NotNull @Valid ModuleInput input) {
        try {
            return transactions.execute(status -> {
                var course = courses.findForUpdateById(courseId)
                        .orElseThrow(() -> new NotFoundException(COURSE_NOT_FOUND));
                if (modules.existsByCourse_IdAndOrderIndex(courseId, input.orderIndex())) {
                    throw new ConflictException(POSITION_TAKEN);
                }
                var module = course.addModule(input.title(), input.orderIndex(), input.description());
                return ModuleResponse.from(modules.save(module));
            });
        } catch (DataIntegrityViolationException exception) {
            if (modules.existsByCourse_IdAndOrderIndex(courseId, input.orderIndex())) {
                throw new ConflictException(POSITION_TAKEN, exception);
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public List<ModuleResponse> listModules(@NotNull @Positive Long courseId) {
        if (!courses.existsById(courseId)) {
            throw new NotFoundException(COURSE_NOT_FOUND);
        }
        return modules.findByCourse_IdOrderByOrderIndexAsc(courseId).stream()
                .map(ModuleResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ModuleResponse getModule(@NotNull @Positive Long id) {
        return modules.findById(id).map(ModuleResponse::from)
                .orElseThrow(() -> new NotFoundException(MODULE_NOT_FOUND));
    }

    public ModuleResponse updateModule(@NotNull @Positive Long id, @NotNull @Valid ModuleInput input) {
        try {
            return transactions.execute(status -> {
                var module = lockModule(id);
                if (module.getOrderIndex() != input.orderIndex() && isPositionTaken(module, input.orderIndex())) {
                    throw new ConflictException(POSITION_TAKEN);
                }
                module.update(input.title(), input.orderIndex(), input.description());
                return ModuleResponse.from(module);
            });
        } catch (DataIntegrityViolationException exception) {
            boolean taken = modules.findById(id)
                    .filter(module -> isPositionTaken(module, input.orderIndex()))
                    .isPresent();
            if (taken) {
                throw new ConflictException(POSITION_TAKEN, exception);
            }
            throw exception;
        }
    }

    public void deleteModule(@NotNull @Positive Long id) {
        try {
            transactions.executeWithoutResult(status -> {
                var module = lockModule(id);
                if (modules.existsLearningHistory(id)) {
                    throw new ConflictException(MODULE_HAS_HISTORY);
                }
                module.getCourse().removeModule(module);
            });
        } catch (DataIntegrityViolationException exception) {
            if (modules.existsLearningHistory(id)) {
                throw new ConflictException(MODULE_HAS_HISTORY, exception);
            }
            throw exception;
        }
    }

    @Transactional
    public LessonResponse createLesson(@NotNull @Positive Long moduleId, @NotNull @Valid LessonInput input) {
        var module = lockModule(moduleId);
        var lesson = module.addLesson(input.title(), input.content(), input.videoUrl());
        return LessonResponse.from(lessons.save(lesson));
    }

    @Transactional(readOnly = true)
    public List<LessonResponse> listLessons(@NotNull @Positive Long moduleId) {
        if (!modules.existsById(moduleId)) {
            throw new NotFoundException(MODULE_NOT_FOUND);
        }
        return lessons.findByModule_IdOrderByIdAsc(moduleId).stream()
                .map(LessonResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public LessonResponse getLesson(@NotNull @Positive Long id) {
        return lessons.findById(id).map(LessonResponse::from)
                .orElseThrow(() -> new NotFoundException(LESSON_NOT_FOUND));
    }

    @Transactional
    public LessonResponse updateLesson(@NotNull @Positive Long id, @NotNull @Valid LessonInput input) {
        Lesson lesson = lockLesson(id);
        lesson.update(input.title(), input.content(), input.videoUrl());
        return LessonResponse.from(lesson);
    }

    public void deleteLesson(@NotNull @Positive Long id) {
        try {
            transactions.executeWithoutResult(status -> {
                var lesson = lockLesson(id);
                if (lessons.existsLearningHistory(id)) {
                    throw new ConflictException(LESSON_HAS_HISTORY);
                }
                lesson.getModule().removeLesson(lesson);
            });
        } catch (DataIntegrityViolationException exception) {
            if (lessons.existsLearningHistory(id)) {
                throw new ConflictException(LESSON_HAS_HISTORY, exception);
            }
            throw exception;
        }
    }

    private CourseModule lockModule(Long id) {
        return modules.findForUpdateById(id).orElseThrow(() -> new NotFoundException(MODULE_NOT_FOUND));
    }

    private Lesson lockLesson(Long id) {
        return lessons.findForUpdateById(id).orElseThrow(() -> new NotFoundException(LESSON_NOT_FOUND));
    }

    private boolean isPositionTaken(CourseModule module, int position) {
        return modules.existsByCourse_IdAndOrderIndexAndIdNot(module.getCourse().getId(), position, module.getId());
    }
}
