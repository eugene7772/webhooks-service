package ru.highload.router.infrastructure.kafka.raw;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import ru.highload.router.application.model.RawWebhookEvent;
import ru.highload.router.application.service.RetryFailureHandler;
import ru.highload.router.application.usecase.RouteWebhookEventUseCase;

@Component
public class RawWebhookEventListener {

    private static final Logger log = LoggerFactory.getLogger(RawWebhookEventListener.class);

    private final ObjectMapper objectMapper;
    private final RouteWebhookEventUseCase routeWebhookEventUseCase;
    private final RetryFailureHandler retryFailureHandler;

    public RawWebhookEventListener(
            ObjectMapper objectMapper,
            RouteWebhookEventUseCase routeWebhookEventUseCase,
            RetryFailureHandler retryFailureHandler
    ) {
        this.objectMapper = objectMapper;
        this.routeWebhookEventUseCase = routeWebhookEventUseCase;
        this.retryFailureHandler = retryFailureHandler;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.raw-webhooks}",
            groupId = "${app.router.raw-consumer-group-id}"
    )
    public void onRawWebhookEvent(String payload) {
        RawWebhookEvent event;
        try {
            event = readEvent(payload);
        } catch (Exception exception) {
            retryFailureHandler.handleRawPayloadFailure(payload, exception);
            return;
        }

        putMdc(event);
        try {
            routeWebhookEventUseCase.route(event);
            log.info(
                    "Routed raw webhook event: eventId={}, sourceKey={}, externalEventId={}",
                    event.eventId(),
                    event.sourceKey(),
                    event.externalEventId()
            );
        } catch (Exception exception) {
            retryFailureHandler.handleRoutingFailure(event, 0, exception);
        } finally {
            MDC.clear();
        }
    }

    private void putMdc(RawWebhookEvent event) {
        MDC.put("correlationId", event.correlationId());
        MDC.put("eventId", event.eventId().toString());
        MDC.put("sourceKey", event.sourceKey());
        MDC.put("externalEventId", event.externalEventId());
    }

    private RawWebhookEvent readEvent(String payload) {
        try {
            return objectMapper.readValue(payload, RawWebhookEvent.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid raw webhook event payload", exception);
        }
    }
}
