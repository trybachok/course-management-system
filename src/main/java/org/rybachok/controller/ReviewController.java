package org.rybachok.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.rybachok.dto.CreateReviewInput;
import org.rybachok.dto.ReviewInput;
import org.rybachok.dto.ReviewResponse;
import org.rybachok.service.ReviewService;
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
public class ReviewController {
    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @PostMapping(path = "/courses/{id}/reviews", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse createReview(@PathVariable @Positive Long id, @Valid @RequestBody CreateReviewInput input) {
        return service.createReview(id, input);
    }

    @GetMapping("/courses/{id}/reviews")
    public List<ReviewResponse> listReviews(@PathVariable @Positive Long id) {
        return service.listReviews(id);
    }

    @PutMapping(path = "/reviews/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ReviewResponse updateReview(@PathVariable @Positive Long id, @Valid @RequestBody ReviewInput input) {
        return service.updateReview(id, input);
    }

    @DeleteMapping("/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteReview(@PathVariable @Positive Long id) {
        service.deleteReview(id);
    }
}
