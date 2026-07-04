package ru.highload.router.application.service;

import org.springframework.stereotype.Component;
import ru.highload.router.application.exception.PermanentRoutingException;
import ru.highload.router.application.model.NormalizedEvent;
import ru.highload.router.infrastructure.kafka.config.RouteConfig;
import ru.highload.router.infrastructure.kafka.config.RouteConfigCache;

import java.util.Comparator;

@Component
public class RouteResolver {

    private final RouteConfigCache routeConfigCache;

    public RouteResolver(RouteConfigCache routeConfigCache) {
        this.routeConfigCache = routeConfigCache;
    }

    public RouteConfig resolve(NormalizedEvent event) {
        return routeConfigCache.findAll()
                .stream()
                .filter(RouteConfig::enabled)
                .filter(route -> route.sourceKey().equals(event.sourceKey()))
                .filter(route -> matches(route.eventTypePattern(), event.eventType()))
                .min(Comparator.comparingInt(RouteConfig::priority))
                .orElseThrow(() -> new PermanentRoutingException(
                        "Route not found: sourceKey=" + event.sourceKey() + ", eventType=" + event.eventType()
                ));
    }

    private boolean matches(String pattern, String eventType) {
        if (pattern.endsWith("*")) {
            return eventType.startsWith(pattern.substring(0, pattern.length() - 1));
        }
        return pattern.equals(eventType);
    }
}
