package ru.highload.router.application.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

@Component
public class RouterMetrics {

    private final MeterRegistry registry;

    public RouterMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public Timer.Sample startTimer() {
        return Timer.start(registry);
    }

    public void recordProcessingDuration(Timer.Sample sample, String sourceKey, String eventType, String outcome) {
        sample.stop(Timer.builder("router_processing_duration")
                .description("Router event processing duration")
                .tag("source", safe(sourceKey))
                .tag("event_type", safe(eventType))
                .tag("outcome", safe(outcome))
                .register(registry));
    }

    public void incrementRouted(String sourceKey, String eventType) {
        counter("router_events_routed_total", "source", safe(sourceKey), "event_type", safe(eventType)).increment();
    }

    public void incrementRetryScheduled(String sourceKey, String retryTopic) {
        counter("router_retry_scheduled_total", "source", safe(sourceKey), "retry_topic", safe(retryTopic)).increment();
    }

    public void incrementDlq(String sourceKey, String errorType) {
        counter("router_dlq_total", "source", safe(sourceKey), "error_type", safe(errorType)).increment();
    }

    public void incrementNormalizationFailure(String sourceKey, String errorType) {
        counter("router_normalization_failures_total", "source", safe(sourceKey), "error_type", safe(errorType)).increment();
    }

    public void incrementReplayCommand(String sourceKey) {
        counter("router_replay_commands_total", "source", safe(sourceKey)).increment();
    }

    public void incrementReplayedEvent(String sourceKey) {
        counter("router_replayed_events_total", "source", safe(sourceKey)).increment();
    }

    private Counter counter(String name, String... tags) {
        return Counter.builder(name).tags(tags).register(registry);
    }

    private String safe(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }
}
