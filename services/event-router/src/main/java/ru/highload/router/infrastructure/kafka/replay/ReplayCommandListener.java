package ru.highload.router.infrastructure.kafka.replay;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import ru.highload.router.application.model.ReplayCommand;
import ru.highload.router.application.usecase.ReplayCommandUseCase;

@Component
public class ReplayCommandListener {

    private static final Logger log = LoggerFactory.getLogger(ReplayCommandListener.class);

    private final ObjectMapper objectMapper;
    private final ReplayCommandUseCase replayCommandUseCase;

    public ReplayCommandListener(ObjectMapper objectMapper, ReplayCommandUseCase replayCommandUseCase) {
        this.objectMapper = objectMapper;
        this.replayCommandUseCase = replayCommandUseCase;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.replay-commands}",
            groupId = "${app.router.raw-consumer-group-id}"
    )
    public void onReplayCommand(String payload) {
        ReplayCommand command = readCommand(payload);
        putMdc(command);
        try {
            replayCommandUseCase.replay(command);
            log.info(
                    "Replayed webhook event: replayCommandId={}, eventId={}, sourceKey={}, externalEventId={}, attempt={}",
                    command.replayCommandId(),
                    command.originalEventId(),
                    command.sourceKey(),
                    command.externalEventId(),
                    command.replayAttempt()
            );
        } finally {
            MDC.clear();
        }
    }

    private ReplayCommand readCommand(String payload) {
        try {
            return objectMapper.readValue(payload, ReplayCommand.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid replay command payload", exception);
        }
    }

    private void putMdc(ReplayCommand command) {
        MDC.put("correlationId", command.correlationId());
        MDC.put("eventId", command.originalEventId().toString());
        MDC.put("sourceKey", command.sourceKey());
        MDC.put("externalEventId", command.externalEventId());
        MDC.put("replayCommandId", command.replayCommandId().toString());
    }
}
