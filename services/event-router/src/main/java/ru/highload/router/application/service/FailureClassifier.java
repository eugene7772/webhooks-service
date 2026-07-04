package ru.highload.router.application.service;

import org.springframework.stereotype.Component;
import ru.highload.router.application.exception.PermanentRoutingException;
import ru.highload.router.application.exception.RetryableRoutingException;

@Component
public class FailureClassifier {

    public boolean isRetryable(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof RetryableRoutingException) {
                return true;
            }
            if (current instanceof PermanentRoutingException || current instanceof IllegalArgumentException) {
                return false;
            }
            current = current.getCause();
        }
        return true;
    }
}
