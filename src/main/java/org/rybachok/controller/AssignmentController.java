package org.rybachok.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.rybachok.dto.AssignmentInput;
import org.rybachok.dto.AssignmentResponse;
import org.rybachok.dto.GradeInput;
import org.rybachok.dto.SubmissionInput;
import org.rybachok.dto.SubmissionResponse;
import org.rybachok.service.AssignmentService;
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
public class AssignmentController {
    private final AssignmentService service;

    public AssignmentController(AssignmentService service) {
        this.service = service;
    }

    @PostMapping(path = "/lessons/{id}/assignments", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentResponse createAssignment(
            @PathVariable @Positive Long id,
            @Valid @RequestBody AssignmentInput input
    ) {
        return service.createAssignment(id, input);
    }

    @GetMapping("/lessons/{id}/assignments")
    public List<AssignmentResponse> listAssignments(@PathVariable @Positive Long id) {
        return service.listAssignments(id);
    }

    @GetMapping("/assignments/{id}")
    public AssignmentResponse getAssignment(@PathVariable @Positive Long id) {
        return service.getAssignment(id);
    }

    @PutMapping(path = "/assignments/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AssignmentResponse updateAssignment(
            @PathVariable @Positive Long id,
            @Valid @RequestBody AssignmentInput input
    ) {
        return service.updateAssignment(id, input);
    }

    @DeleteMapping("/assignments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAssignment(@PathVariable @Positive Long id) {
        service.deleteAssignment(id);
    }

    @GetMapping("/users/{id}/assignments")
    public List<AssignmentResponse> listStudentAssignments(@PathVariable @Positive Long id) {
        return service.listStudentAssignments(id);
    }

    @PostMapping(path = "/assignments/{id}/submissions", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SubmissionResponse submitWork(@PathVariable @Positive Long id, @Valid @RequestBody SubmissionInput input) {
        return service.submitWork(id, input);
    }

    @GetMapping("/assignments/{id}/submissions")
    public List<SubmissionResponse> listAssignmentSubmissions(@PathVariable @Positive Long id) {
        return service.listAssignmentSubmissions(id);
    }

    @GetMapping("/users/{id}/submissions")
    public List<SubmissionResponse> listStudentSubmissions(@PathVariable @Positive Long id) {
        return service.listStudentSubmissions(id);
    }

    @PutMapping(path = "/submissions/{id}/grade", consumes = MediaType.APPLICATION_JSON_VALUE)
    public SubmissionResponse gradeSubmission(@PathVariable @Positive Long id, @Valid @RequestBody GradeInput input) {
        return service.gradeSubmission(id, input);
    }
}
