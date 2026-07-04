package ru.highload.router.infrastructure.kafka.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class RouteConfigListener {

    private static final Logger log = LoggerFactory.getLogger(RouteConfigListener.class);

    private final ObjectMapper objectMapper;
    private final RouteConfigCache cache;
    private final RouterReadinessManager readinessManager;

    public RouteConfigListener(
            ObjectMapper objectMapper,
            RouteConfigCache cache,
            RouterReadinessManager readinessManager
    ) {
        this.objectMapper = objectMapper;
        this.cache = cache;
        this.readinessManager = readinessManager;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.route-config}",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void onRouteConfig(String payload) {
        RouteConfig config = readConfig(payload);
        cache.put(config);
        readinessManager.markConfigLoaded();
        log.info(
                "Loaded route config: sourceKey={}, eventTypePattern={}, targetTopic={}, enabled={}",
                config.sourceKey(),
                config.eventTypePattern(),
                config.targetTopic(),
                config.enabled()
        );
    }

    private RouteConfig readConfig(String payload) {
        try {
            return objectMapper.readValue(payload, RouteConfig.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid route config payload", exception);
        }
    }
}
