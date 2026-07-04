package ru.highload.gateway.infrastructure.kafka.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class SourceConfigListener {

    private static final Logger log = LoggerFactory.getLogger(SourceConfigListener.class);

    private final ObjectMapper objectMapper;
    private final SourceConfigCache cache;
    private final GatewayReadinessManager readinessManager;

    public SourceConfigListener(
            ObjectMapper objectMapper,
            SourceConfigCache cache,
            GatewayReadinessManager readinessManager
    ) {
        this.objectMapper = objectMapper;
        this.cache = cache;
        this.readinessManager = readinessManager;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.source-config}",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void onSourceConfig(String payload) {
        SourceConfig config = readConfig(payload);
        cache.put(config);
        readinessManager.markConfigLoaded();
        log.info("Loaded source config: sourceKey={}, enabled={}", config.sourceKey(), config.enabled());
    }

    private SourceConfig readConfig(String payload) {
        try {
            return objectMapper.readValue(payload, SourceConfig.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid source config payload", exception);
        }
    }
}
