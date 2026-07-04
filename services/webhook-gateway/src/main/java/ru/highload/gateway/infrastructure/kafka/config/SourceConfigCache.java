package ru.highload.gateway.infrastructure.kafka.config;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class SourceConfigCache {

    private final ConcurrentMap<String, SourceConfig> configsBySourceKey = new ConcurrentHashMap<>();

    public void put(SourceConfig config) {
        configsBySourceKey.put(config.sourceKey(), config);
    }

    public Optional<SourceConfig> findBySourceKey(String sourceKey) {
        return Optional.ofNullable(configsBySourceKey.get(sourceKey));
    }

    public Collection<SourceConfig> findAll() {
        return configsBySourceKey.values();
    }

    public boolean isInitialized() {
        return !configsBySourceKey.isEmpty();
    }
}
