package ru.highload.audit.api.rest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.highload.audit.application.usecase.ConfigurationNotFoundException;

@RestControllerAdvice
public class RestExceptionHandler {

    @ExceptionHandler(ConfigurationNotFoundException.class)
    public ProblemDetail handleConfigurationNotFound(ConfigurationNotFoundException exception) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        problem.setTitle("Configuration not found");
        problem.setDetail(exception.getMessage());
        return problem;
    }
}
