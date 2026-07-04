package ru.highload.gateway.api.rest;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.highload.gateway.application.exception.WebhookException;

@RestControllerAdvice
public class RestExceptionHandler {

    @ExceptionHandler(WebhookException.class)
    public ProblemDetail handleWebhookException(WebhookException exception) {
        ProblemDetail problem = ProblemDetail.forStatus(exception.getStatus());
        problem.setTitle("Webhook request rejected");
        problem.setDetail(exception.getMessage());
        return problem;
    }
}
