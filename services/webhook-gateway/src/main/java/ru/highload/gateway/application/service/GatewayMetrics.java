package ru.highload.gateway.application.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class GatewayMetrics {

    private final MeterRegistry registry;

    public GatewayMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public Timer.Sample startTimer() {
        return Timer.start(registry);
    }

    public void recordRequestDuration(Timer.Sample sample, String sourceKey, String outcome) {
        sample.stop(Timer.builder("webhook_request_duration")
                .description("Webhook request processing duration")
                .tag("source", safe(sourceKey))
                .tag("outcome", safe(outcome))
                .register(registry));
    }

    public void incrementRequest(String sourceKey, String status) {
        counter("webhook_requests_total", "source", safe(sourceKey), "status", safe(status)).increment();
    }

    public void incrementAccepted(String sourceKey) {
        counter("webhook_accepted_total", "source", safe(sourceKey)).increment();
    }

    public void incrementDuplicate(String sourceKey) {
        counter("webhook_duplicates_total", "source", safe(sourceKey)).increment();
    }

    public void incrementRejected(String sourceKey, int status) {
        counter("webhook_rejected_total", "source", safe(sourceKey), "status", Integer.toString(status)).increment();
    }

    public void incrementPublishFailure(String sourceKey) {
        counter("webhook_publish_failures_total", "source", safe(sourceKey)).increment();
    }

    public void recordPayloadSize(String sourceKey, int bytes) {
        registry.summary("webhook_payload_size_bytes", "source", safe(sourceKey)).record(bytes);
    }

    public void recordKafkaPublishDuration(String topic, long durationNanos) {
        Timer.builder("kafka_produce_duration")
                .description("Kafka producer send duration")
                .tag("topic", safe(topic))
                .register(registry)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void incrementKafkaProduceFailure(String topic, String error) {
        counter("kafka_produce_failures_total", "topic", safe(topic), "error", safe(error)).increment();
    }

    private Counter counter(String name, String... tags) {
        return Counter.builder(name).tags(tags).register(registry);
    }

    private String safe(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }
}
