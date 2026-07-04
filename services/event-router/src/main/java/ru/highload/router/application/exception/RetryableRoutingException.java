package ru.highload.router.application.exception;

public class RetryableRoutingException extends RuntimeException {

    public RetryableRoutingException(String message, Throwable cause) {
        super(message, cause);
    }
}
