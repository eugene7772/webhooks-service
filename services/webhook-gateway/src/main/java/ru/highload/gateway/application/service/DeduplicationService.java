package ru.highload.gateway.application.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import ru.highload.gateway.application.config.DeduplicationProperties;
import ru.highload.gateway.application.model.DeduplicationDecision;

import java.util.UUID;

@Service
public class DeduplicationService {

    private static final Logger log = LoggerFactory.getLogger(DeduplicationService.class);

    private final StringRedisTemplate redisTemplate;
    private final DeduplicationProperties properties;

    public DeduplicationService(StringRedisTemplate redisTemplate, DeduplicationProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    public DeduplicationDecision reserve(String sourceKey, String externalEventId, UUID eventId, String correlationId) {
        String key = key(sourceKey, externalEventId);
        try {
            Boolean reserved = redisTemplate.opsForValue()
                    .setIfAbsent(key, "PROCESSING:" + eventId, properties.processingTtl());
            if (Boolean.TRUE.equals(reserved)) {
                return DeduplicationDecision.newReservation();
            }
            return DeduplicationDecision.existingDuplicate();
        } catch (RedisConnectionFailureException exception) {
            log.warn(
                    "Redis unavailable, deduplication skipped: sourceKey={}, externalEventId={}, correlationId={}",
                    sourceKey,
                    externalEventId,
                    correlationId
            );
            return DeduplicationDecision.degradedMode();
        } catch (RuntimeException exception) {
            log.warn(
                    "Redis error, deduplication skipped: sourceKey={}, externalEventId={}, correlationId={}",
                    sourceKey,
                    externalEventId,
                    correlationId,
                    exception
            );
            return DeduplicationDecision.degradedMode();
        }
    }

    public void markPublished(String sourceKey, String externalEventId, UUID eventId) {
        try {
            redisTemplate.opsForValue().set(key(sourceKey, externalEventId), "PUBLISHED:" + eventId, properties.publishedTtl());
        } catch (RuntimeException exception) {
            log.warn("Failed to mark deduplication key as published: sourceKey={}, externalEventId={}", sourceKey, externalEventId, exception);
        }
    }

    public void release(String sourceKey, String externalEventId) {
        try {
            redisTemplate.delete(key(sourceKey, externalEventId));
        } catch (RuntimeException exception) {
            log.warn("Failed to release deduplication key: sourceKey={}, externalEventId={}", sourceKey, externalEventId, exception);
        }
    }

    private String key(String sourceKey, String externalEventId) {
        return "dedup:" + sourceKey + ":" + externalEventId;
    }
}
