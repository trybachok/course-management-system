package org.rybachok.service;

import org.rybachok.dto.CatalogInput;
import org.rybachok.dto.CatalogItem;
import org.rybachok.entity.Category;
import org.rybachok.entity.Tag;
import org.rybachok.repository.CategoryRepository;
import org.rybachok.repository.CourseRepository;
import org.rybachok.repository.TagRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

@Service
public class CatalogService {
    private static final Sort BY_ID = Sort.by("id");
    private static final String CATEGORY_EXISTS = "Категория с таким названием уже есть";
    private static final String TAG_EXISTS = "Тег с таким названием уже есть";
    private static final String CATEGORY_IN_USE = "Категория используется в курсе";
    private static final String TAG_IN_USE = "Тег используется в курсе";

    private final CategoryRepository categories;
    private final TagRepository tags;
    private final CourseRepository courses;
    private final TransactionTemplate transactions;

    public CatalogService(
            CategoryRepository categories,
            TagRepository tags,
            CourseRepository courses,
            TransactionTemplate transactions
    ) {
        this.categories = categories;
        this.tags = tags;
        this.courses = courses;
        this.transactions = transactions;
    }

    public CatalogItem createCategory(CatalogInput input) {
        String name = input.name();
        if (categories.existsByName(name)) {
            throw new ConflictException(CATEGORY_EXISTS);
        }
        return withConflictCheck(() -> toItem(categories.save(new Category(name))),
                () -> categories.existsByName(name), CATEGORY_EXISTS);
    }

    @Transactional(readOnly = true)
    public List<CatalogItem> listCategories() {
        return categories.findAll(BY_ID).stream().map(CatalogService::toItem).toList();
    }

    @Transactional(readOnly = true)
    public CatalogItem getCategory(Long id) {
        return toItem(requireCategory(id));
    }

    public CatalogItem updateCategory(Long id, CatalogInput input) {
        String name = input.name();
        return withConflictCheck(() -> transactions.execute(status -> {
            Category category = requireCategory(id);
            if (!category.getName().equals(name) && categories.existsByNameAndIdNot(name, id)) {
                throw new ConflictException(CATEGORY_EXISTS);
            }
            category.rename(name);
            return toItem(category);
        }), () -> categories.existsByNameAndIdNot(name, id), CATEGORY_EXISTS);
    }

    public void deleteCategory(Long id) {
        withConflictCheck(() -> transactions.execute(status -> {
            Category category = requireCategory(id);
            if (courses.existsByCategory_Id(id)) {
                throw new ConflictException(CATEGORY_IN_USE);
            }
            categories.delete(category);
            return null;
        }), () -> courses.existsByCategory_Id(id), CATEGORY_IN_USE);
    }

    public CatalogItem createTag(CatalogInput input) {
        String name = input.name();
        if (tags.existsByName(name)) {
            throw new ConflictException(TAG_EXISTS);
        }
        return withConflictCheck(() -> toItem(tags.save(new Tag(name))),
                () -> tags.existsByName(name), TAG_EXISTS);
    }

    @Transactional(readOnly = true)
    public List<CatalogItem> listTags() {
        return tags.findAll(BY_ID).stream().map(CatalogService::toItem).toList();
    }

    @Transactional(readOnly = true)
    public CatalogItem getTag(Long id) {
        return toItem(requireTag(id));
    }

    public CatalogItem updateTag(Long id, CatalogInput input) {
        String name = input.name();
        return withConflictCheck(() -> transactions.execute(status -> {
            Tag tag = requireTag(id);
            if (!tag.getName().equals(name) && tags.existsByNameAndIdNot(name, id)) {
                throw new ConflictException(TAG_EXISTS);
            }
            tag.rename(name);
            return toItem(tag);
        }), () -> tags.existsByNameAndIdNot(name, id), TAG_EXISTS);
    }

    public void deleteTag(Long id) {
        withConflictCheck(() -> transactions.execute(status -> {
            Tag tag = requireTag(id);
            if (courses.existsByTags_Id(id)) {
                throw new ConflictException(TAG_IN_USE);
            }
            tags.delete(tag);
            return null;
        }), () -> courses.existsByTags_Id(id), TAG_IN_USE);
    }

    private static <T> T withConflictCheck(Supplier<T> operation, BooleanSupplier conflictExists, String message) {
        try {
            return operation.get();
        } catch (DataIntegrityViolationException exception) {
            if (conflictExists.getAsBoolean()) {
                throw new ConflictException(message, exception);
            }
            throw exception;
        }
    }

    private Category requireCategory(Long id) {
        return categories.findById(id).orElseThrow(() -> new NotFoundException("Категория не найдена"));
    }

    private Tag requireTag(Long id) {
        return tags.findById(id).orElseThrow(() -> new NotFoundException("Тег не найден"));
    }

    private static CatalogItem toItem(Category category) {
        return new CatalogItem(category.getId(), category.getName());
    }

    private static CatalogItem toItem(Tag tag) {
        return new CatalogItem(tag.getId(), tag.getName());
    }
}
