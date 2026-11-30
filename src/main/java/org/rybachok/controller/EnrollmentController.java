package org.rybachok.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.rybachok.dto.CourseSummary;
import org.rybachok.dto.EnrollmentResponse;
import org.rybachok.dto.EnrollmentStatusInput;
import org.rybachok.dto.StudentInput;
import org.rybachok.dto.UserResponse;
import org.rybachok.service.EnrollmentService;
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
public class EnrollmentController {
    private final EnrollmentService service;

    public EnrollmentController(EnrollmentService service) {
        this.service = service;
    }

    @PostMapping(path = "/courses/{id}/enrollments", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public EnrollmentResponse enroll(@PathVariable @Positive Long id, @Valid @RequestBody StudentInput input) {
        return service.enroll(id, input.studentId());
    }

    @PutMapping(path = "/courses/{id}/enrollments/{studentId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public EnrollmentResponse setEnrollmentStatus(
            @PathVariable @Positive Long id,
            @PathVariable @Positive Long studentId,
            @Valid @RequestBody EnrollmentStatusInput input
    ) {
        return service.setEnrollmentStatus(id, studentId, input.status());
    }

    @DeleteMapping("/courses/{id}/enrollments/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unenroll(@PathVariable @Positive Long id, @PathVariable @Positive Long studentId) {
        service.unenroll(id, studentId);
    }

    @GetMapping("/courses/{id}/students")
    public List<UserResponse> listStudents(@PathVariable @Positive Long id) {
        return service.listStudents(id);
    }

    @GetMapping("/users/{id}/courses")
    public List<CourseSummary> listStudentCourses(@PathVariable @Positive Long id) {
        return service.listStudentCourses(id);
    }
}
