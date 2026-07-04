package ru.highload.router.application.exception;

public class PermanentRoutingException extends RuntimeException {

    public PermanentRoutingException(String message) {
        super(message);
    }

    public PermanentRoutingException(String message, Throwable cause) {
        super(message, cause);
    }
}
