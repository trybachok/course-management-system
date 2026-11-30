package org.rybachok.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.rybachok.dto.LessonInput;
import org.rybachok.dto.LessonResponse;
import org.rybachok.dto.ModuleInput;
import org.rybachok.dto.ModuleResponse;
import org.rybachok.service.ContentService;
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
public class ContentController {
    private final ContentService service;

    public ContentController(ContentService service) {
        this.service = service;
    }

    @PostMapping(path = "/courses/{id}/modules", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ModuleResponse createModule(@PathVariable @Positive Long id, @Valid @RequestBody ModuleInput input) {
        return service.createModule(id, input);
    }

    @GetMapping("/courses/{id}/modules")
    public List<ModuleResponse> listModules(@PathVariable @Positive Long id) {
        return service.listModules(id);
    }

    @GetMapping("/modules/{id}")
    public ModuleResponse getModule(@PathVariable @Positive Long id) {
        return service.getModule(id);
    }

    @PutMapping(path = "/modules/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ModuleResponse updateModule(@PathVariable @Positive Long id, @Valid @RequestBody ModuleInput input) {
        return service.updateModule(id, input);
    }

    @DeleteMapping("/modules/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteModule(@PathVariable @Positive Long id) {
        service.deleteModule(id);
    }

    @PostMapping(path = "/modules/{id}/lessons", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public LessonResponse createLesson(@PathVariable @Positive Long id, @Valid @RequestBody LessonInput input) {
        return service.createLesson(id, input);
    }

    @GetMapping("/modules/{id}/lessons")
    public List<LessonResponse> listLessons(@PathVariable @Positive Long id) {
        return service.listLessons(id);
    }

    @GetMapping("/lessons/{id}")
    public LessonResponse getLesson(@PathVariable @Positive Long id) {
        return service.getLesson(id);
    }

    @PutMapping(path = "/lessons/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public LessonResponse updateLesson(@PathVariable @Positive Long id, @Valid @RequestBody LessonInput input) {
        return service.updateLesson(id, input);
    }

    @DeleteMapping("/lessons/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLesson(@PathVariable @Positive Long id) {
        service.deleteLesson(id);
    }
}
