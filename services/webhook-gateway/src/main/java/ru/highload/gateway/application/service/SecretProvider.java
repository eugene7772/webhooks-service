package ru.highload.gateway.application.service;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class SecretProvider {

    private final Environment environment;

    public SecretProvider(Environment environment) {
        this.environment = environment;
    }

    public Optional<String> getSecret(String reference) {
        if (reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(environment.getProperty(reference))
                .filter(secret -> !secret.isBlank());
    }
}
