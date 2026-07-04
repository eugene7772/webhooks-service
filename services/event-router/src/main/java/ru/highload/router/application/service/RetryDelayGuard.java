package ru.highload.router.application.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Component
public class RetryDelayGuard {

    private final Clock clock;

    public RetryDelayGuard(Clock clock) {
        this.clock = clock;
    }

    public void waitUntil(Instant notBefore) {
        if (notBefore == null) {
            return;
        }
        Duration delay = Duration.between(Instant.now(clock), notBefore);
        if (delay.isNegative() || delay.isZero()) {
            return;
        }
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting retry delay", exception);
        }
    }
}
