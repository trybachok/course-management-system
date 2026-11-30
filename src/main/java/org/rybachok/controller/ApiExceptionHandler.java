package org.rybachok.controller;

import com.fasterxml.jackson.databind.JsonMappingException;
import jakarta.validation.ConstraintViolationException;
import org.rybachok.service.ConflictException;
import org.rybachok.service.InvalidInputException;
import org.rybachok.service.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.beans.PropertyEditorSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @InitBinder
    void bindDecimalIds(WebDataBinder binder) {
        binder.registerCustomEditor(Long.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String text) {
                setValue(Long.valueOf(text));
            }
        });
    }

    @ExceptionHandler(InvalidInputException.class)
    ResponseEntity<Object> invalidInput(InvalidInputException exception) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage(), List.of(), HttpHeaders.EMPTY);
    }

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<Object> notFound(NotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), List.of(), HttpHeaders.EMPTY);
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<Object> conflict(ConflictException exception) {
        return error(HttpStatus.CONFLICT, exception.getMessage(), List.of(), HttpHeaders.EMPTY);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<Object> constraintViolation(ConstraintViolationException exception) {
        var violations = exception.getConstraintViolations().stream()
                .map(violation -> new Violation(
                        violation.getPropertyPath().toString().replaceFirst("^[^.]+\\.(input\\.)?", ""),
                        violation.getMessage()))
                .toList();
        return error(HttpStatus.BAD_REQUEST, "Проверьте значения полей", violations, HttpHeaders.EMPTY);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        var violations = exception.getBindingResult().getFieldErrors().stream()
                .map(ApiExceptionHandler::fieldViolation)
                .toList();
        return error(status, "Проверьте значения полей", violations, headers);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        if (status.is5xxServerError()) {
            return handleExceptionInternal(exception, null, headers, status, request);
        }
        var violations = new ArrayList<Violation>();
        for (var result : exception.getParameterValidationResults()) {
            if (result instanceof ParameterErrors errors) {
                errors.getFieldErrors().stream().map(ApiExceptionHandler::fieldViolation).forEach(violations::add);
            } else {
                String name = Objects.toString(result.getMethodParameter().getParameterName(), "parameter");
                result.getResolvableErrors().forEach(error ->
                        violations.add(new Violation(name, Objects.toString(error.getDefaultMessage(), "Некорректное значение"))));
            }
        }
        return error(status, "Проверьте значения полей", violations, headers);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        var violations = exception instanceof MethodArgumentTypeMismatchException argument
                ? List.of(new Violation(argument.getName(), "Некорректный тип значения")) : List.<Violation>of();
        return error(status, "Некорректный параметр запроса", violations, headers);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        List<Violation> violations = List.of();
        if (exception.getCause() instanceof JsonMappingException mapping) {
            var field = new StringBuilder();
            for (var reference : mapping.getPath()) {
                if (reference.getFieldName() != null) {
                    if (!field.isEmpty()) {
                        field.append('.');
                    }
                    field.append(reference.getFieldName());
                } else if (reference.getIndex() >= 0) {
                    field.append('[').append(reference.getIndex()).append(']');
                }
            }
            if (!field.isEmpty() && field.length() <= 200) {
                violations = List.of(new Violation(field.toString(), "Некорректное значение поля"));
            }
        }
        return error(status, "Некорректное тело запроса", violations, headers);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        if (status.is5xxServerError() && request instanceof ServletWebRequest web) {
            logFailure(exception, web);
        }
        String message = switch (status.value()) {
            case 404 -> "Ресурс не найден";
            case 405 -> "HTTP-метод не поддерживается";
            case 406 -> "Запрошенный формат ответа не поддерживается";
            case 415 -> "Тело запроса должно иметь тип application/json";
            default -> status.is5xxServerError() ? "Внутренняя ошибка сервера" : "Некорректный запрос";
        };
        return super.handleExceptionInternal(exception,
                new ErrorResponse(status.value(), code(status), message, List.of()), jsonHeaders(headers), status, request);
    }

    private static void logFailure(Exception exception, ServletWebRequest web) {
        var request = web.getRequest();
        Object path = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        Object variables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        var ids = new ArrayList<String>();
        if (variables instanceof Map<?, ?> values) {
            values.forEach((key, value) -> {
                if (value instanceof String text && text.matches("[0-9]{1,19}")) {
                    ids.add(key + "=" + text);
                }
            });
        }
        Throwable cause = exception;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        LOG.error("Сбой {} {} ids={} exception={} cause={}", request.getMethod(), path, ids,
                exception.getClass().getName(), cause.getClass().getName());
    }

    private static Violation fieldViolation(FieldError error) {
        return new Violation(error.getField(), Objects.toString(error.getDefaultMessage(), "Некорректное значение"));
    }

    private static ResponseEntity<Object> error(
            HttpStatusCode status, String message, List<Violation> violations, HttpHeaders headers
    ) {
        return new ResponseEntity<>(new ErrorResponse(status.value(), code(status), message, violations),
                jsonHeaders(headers), status);
    }

    private static HttpHeaders jsonHeaders(HttpHeaders headers) {
        var result = new HttpHeaders();
        result.putAll(headers);
        result.setContentType(MediaType.APPLICATION_JSON);
        return result;
    }

    private static String code(HttpStatusCode status) {
        return switch (status.value()) {
            case 404 -> "NOT_FOUND";
            case 409 -> "CONFLICT";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            default -> status.is5xxServerError() ? "INTERNAL_ERROR" : "INVALID_INPUT";
        };
    }

    record ErrorResponse(int status, String code, String message, List<Violation> violations) {
    }

    record Violation(String field, String message) {
    }
}
