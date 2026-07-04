package ru.highload.audit.infrastructure.kafka.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.highload.audit.infrastructure.persistence.RoutingRuleRepository;
import ru.highload.audit.infrastructure.persistence.WebhookSourceRepository;

@Component
@ConditionalOnProperty(name = "app.config-publisher.enabled", havingValue = "true", matchIfMissing = true)
public class ConfigurationSnapshotPublisher {

    private static final Logger log = LoggerFactory.getLogger(ConfigurationSnapshotPublisher.class);

    private final WebhookSourceRepository sourceRepository;
    private final RoutingRuleRepository routingRuleRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final ConfigTopicProperties topics;

    public ConfigurationSnapshotPublisher(
            WebhookSourceRepository sourceRepository,
            RoutingRuleRepository routingRuleRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            ConfigTopicProperties topics
    ) {
        this.sourceRepository = sourceRepository;
        this.routingRuleRepository = routingRuleRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topics = topics;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional(readOnly = true)
    public void publishSnapshotOnStartup() {
        publishSourceConfigs();
        publishRouteConfigs();
    }

    private void publishSourceConfigs() {
        sourceRepository.findAll(Sort.by(Sort.Direction.ASC, "sourceKey"))
                .forEach(source -> {
                    SourceConfigEvent event = SourceConfigEvent.from(source);
                    kafkaTemplate.send(topics.sourceConfig(), event.sourceKey(), toJson(event));
                    log.info("Published source config snapshot: sourceKey={}", event.sourceKey());
                });
    }

    private void publishRouteConfigs() {
        routingRuleRepository.findAll()
                .forEach(rule -> {
                    RouteConfigEvent event = RouteConfigEvent.from(rule);
                    kafkaTemplate.send(topics.routeConfig(), event.id().toString(), toJson(event));
                    log.info(
                            "Published route config snapshot: sourceKey={}, eventTypePattern={}, targetTopic={}",
                            event.sourceKey(),
                            event.eventTypePattern(),
                            event.targetTopic()
                    );
                });
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize config event", exception);
        }
    }
}
