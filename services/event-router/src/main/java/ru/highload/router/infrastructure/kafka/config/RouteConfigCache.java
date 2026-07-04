package ru.highload.router.infrastructure.kafka.config;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class RouteConfigCache {

    private final ConcurrentMap<UUID, RouteConfig> configsById = new ConcurrentHashMap<>();

    public void put(RouteConfig config) {
        configsById.put(config.id(), config);
    }

    public Optional<RouteConfig> findById(UUID id) {
        return Optional.ofNullable(configsById.get(id));
    }

    public Collection<RouteConfig> findAll() {
        return configsById.values();
    }

    public boolean isInitialized() {
        return !configsById.isEmpty();
    }
}
