package ru.highload.router.infrastructure.kafka.retry;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import ru.highload.router.application.model.RetryWebhookEvent;
import ru.highload.router.application.service.RetryDelayGuard;
import ru.highload.router.application.service.RetryFailureHandler;
import ru.highload.router.application.usecase.RouteWebhookEventUseCase;

@Component
public class RetryWebhookEventListener {

    private static final Logger log = LoggerFactory.getLogger(RetryWebhookEventListener.class);

    private final ObjectMapper objectMapper;
    private final RouteWebhookEventUseCase routeWebhookEventUseCase;
    private final RetryFailureHandler retryFailureHandler;
    private final RetryDelayGuard retryDelayGuard;

    public RetryWebhookEventListener(
            ObjectMapper objectMapper,
            RouteWebhookEventUseCase routeWebhookEventUseCase,
            RetryFailureHandler retryFailureHandler,
            RetryDelayGuard retryDelayGuard
    ) {
        this.objectMapper = objectMapper;
        this.routeWebhookEventUseCase = routeWebhookEventUseCase;
        this.retryFailureHandler = retryFailureHandler;
        this.retryDelayGuard = retryDelayGuard;
    }

    @KafkaListener(
            topics = {
                    "${app.kafka.topics.router-retry-1m}",
                    "${app.kafka.topics.router-retry-5m}",
                    "${app.kafka.topics.router-retry-30m}"
            },
            groupId = "${app.router.raw-consumer-group-id}"
    )
    public void onRetryWebhookEvent(String payload) {
        RetryWebhookEvent retryEvent = readEvent(payload);
        retryDelayGuard.waitUntil(retryEvent.notBefore());
        putMdc(retryEvent);
        try {
            routeWebhookEventUseCase.route(retryEvent.event());
            log.info(
                    "Retried raw webhook event: eventId={}, sourceKey={}, externalEventId={}, attempt={}",
                    retryEvent.event().eventId(),
                    retryEvent.event().sourceKey(),
                    retryEvent.event().externalEventId(),
                    retryEvent.attempt()
            );
        } catch (Exception exception) {
            retryFailureHandler.handleRoutingFailure(retryEvent.event(), retryEvent.attempt(), exception);
        } finally {
            MDC.clear();
        }
    }

    private void putMdc(RetryWebhookEvent retryEvent) {
        MDC.put("correlationId", retryEvent.event().correlationId());
        MDC.put("eventId", retryEvent.event().eventId().toString());
        MDC.put("sourceKey", retryEvent.event().sourceKey());
        MDC.put("externalEventId", retryEvent.event().externalEventId());
        MDC.put("retryAttempt", Integer.toString(retryEvent.attempt()));
    }

    private RetryWebhookEvent readEvent(String payload) {
        try {
            return objectMapper.readValue(payload, RetryWebhookEvent.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid retry webhook event payload", exception);
        }
    }
}
