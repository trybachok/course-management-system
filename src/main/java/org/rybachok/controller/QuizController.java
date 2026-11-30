package org.rybachok.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.rybachok.dto.AttemptInput;
import org.rybachok.dto.QuizInput;
import org.rybachok.dto.QuizResponse;
import org.rybachok.dto.QuizSubmissionResponse;
import org.rybachok.service.QuizService;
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
public class QuizController {
    private final QuizService service;

    public QuizController(QuizService service) {
        this.service = service;
    }

    @PostMapping(path = "/modules/{id}/quiz", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public QuizResponse createQuiz(@PathVariable @Positive Long id, @Valid @RequestBody QuizInput input) {
        return service.createQuiz(id, input);
    }

    @GetMapping("/modules/{id}/quiz")
    public QuizResponse getQuiz(@PathVariable @Positive Long id) {
        return service.getQuiz(id);
    }

    @PutMapping(path = "/modules/{id}/quiz", consumes = MediaType.APPLICATION_JSON_VALUE)
    public QuizResponse updateQuiz(@PathVariable @Positive Long id, @Valid @RequestBody QuizInput input) {
        return service.updateQuiz(id, input);
    }

    @DeleteMapping("/modules/{id}/quiz")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteQuiz(@PathVariable @Positive Long id) {
        service.deleteQuiz(id);
    }

    @PostMapping(path = "/quizzes/{id}/results", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public QuizSubmissionResponse takeQuiz(@PathVariable @Positive Long id, @Valid @RequestBody AttemptInput input) {
        return service.takeQuiz(id, input);
    }

    @GetMapping("/quizzes/{id}/results")
    public List<QuizSubmissionResponse> listQuizResults(@PathVariable @Positive Long id) {
        return service.listQuizResults(id);
    }

    @GetMapping("/users/{id}/quiz-results")
    public List<QuizSubmissionResponse> listStudentResults(@PathVariable @Positive Long id) {
        return service.listStudentResults(id);
    }
}
