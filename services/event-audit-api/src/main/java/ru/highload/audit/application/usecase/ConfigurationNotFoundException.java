package ru.highload.audit.application.usecase;

public class ConfigurationNotFoundException extends RuntimeException {

    public ConfigurationNotFoundException(String message) {
        super(message);
    }
}
