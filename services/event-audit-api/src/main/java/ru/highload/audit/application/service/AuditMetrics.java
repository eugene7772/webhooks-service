package ru.highload.audit.application.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

@Component
public class AuditMetrics {

    private final MeterRegistry registry;

    public AuditMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public Timer.Sample startTimer() {
        return Timer.start(registry);
    }

    public void incrementSaved(String status) {
        counter("audit_events_saved_total", "status", safe(status)).increment();
    }

    public void incrementSaveFailure(String status, String errorType) {
        counter("audit_event_save_failures_total", "status", safe(status), "error_type", safe(errorType)).increment();
    }

    public void recordSaveDuration(Timer.Sample sample, String status, String outcome) {
        sample.stop(Timer.builder("audit_event_save_duration")
                .description("Audit event save duration")
                .tag("status", safe(status))
                .tag("outcome", safe(outcome))
                .register(registry));
    }

    public void incrementReplayRequest(String status) {
        counter("audit_replay_requests_total", "status", safe(status)).increment();
    }

    private Counter counter(String name, String... tags) {
        return Counter.builder(name).tags(tags).register(registry);
    }

    private String safe(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }
}
