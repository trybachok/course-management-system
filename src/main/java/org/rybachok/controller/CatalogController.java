package org.rybachok.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.rybachok.dto.CatalogInput;
import org.rybachok.dto.CatalogItem;
import org.rybachok.service.CatalogService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class CatalogController {
    private final CatalogService service;

    public CatalogController(CatalogService service) {
        this.service = service;
    }

    @PostMapping(path = "/categories", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogItem createCategory(@Valid @RequestBody CatalogInput input) {
        return service.createCategory(input);
    }

    @GetMapping("/categories")
    public List<CatalogItem> listCategories() {
        return service.listCategories();
    }

    @GetMapping("/categories/{id}")
    public CatalogItem getCategory(@PathVariable @Positive Long id) {
        return service.getCategory(id);
    }

    @PutMapping(path = "/categories/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public CatalogItem updateCategory(@PathVariable @Positive Long id, @Valid @RequestBody CatalogInput input) {
        return service.updateCategory(id, input);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable @Positive Long id) {
        service.deleteCategory(id);
    }

    @PostMapping(path = "/tags", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogItem createTag(@Valid @RequestBody CatalogInput input) {
        return service.createTag(input);
    }

    @GetMapping("/tags")
    public List<CatalogItem> listTags() {
        return service.listTags();
    }

    @GetMapping("/tags/{id}")
    public CatalogItem getTag(@PathVariable @Positive Long id) {
        return service.getTag(id);
    }

    @PutMapping(path = "/tags/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public CatalogItem updateTag(@PathVariable @Positive Long id, @Valid @RequestBody CatalogInput input) {
        return service.updateTag(id, input);
    }

    @DeleteMapping("/tags/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTag(@PathVariable @Positive Long id) {
        service.deleteTag(id);
    }
}
