package ru.highload.audit.application.usecase;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.highload.audit.api.dto.RoutingRuleResponse;
import ru.highload.audit.api.dto.WebhookSourceResponse;
import ru.highload.audit.infrastructure.persistence.RoutingRuleRepository;
import ru.highload.audit.infrastructure.persistence.WebhookSourceRepository;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ConfigurationQueryService {

    private final WebhookSourceRepository sourceRepository;
    private final RoutingRuleRepository routingRuleRepository;

    public ConfigurationQueryService(
            WebhookSourceRepository sourceRepository,
            RoutingRuleRepository routingRuleRepository
    ) {
        this.sourceRepository = sourceRepository;
        this.routingRuleRepository = routingRuleRepository;
    }

    public List<WebhookSourceResponse> findSources() {
        return sourceRepository.findAll(Sort.by(Sort.Direction.ASC, "sourceKey"))
                .stream()
                .map(WebhookSourceResponse::from)
                .toList();
    }

    public WebhookSourceResponse getSource(UUID id) {
        return sourceRepository.findById(id)
                .map(WebhookSourceResponse::from)
                .orElseThrow(() -> new ConfigurationNotFoundException("Webhook source not found: " + id));
    }

    public List<RoutingRuleResponse> findRoutes() {
        return routingRuleRepository.findAll()
                .stream()
                .map(RoutingRuleResponse::from)
                .sorted(Comparator
                        .comparing(RoutingRuleResponse::sourceKey)
                        .thenComparingInt(RoutingRuleResponse::priority)
                        .thenComparing(RoutingRuleResponse::eventTypePattern))
                .toList();
    }

    public RoutingRuleResponse getRoute(UUID id) {
        return routingRuleRepository.findById(id)
                .map(RoutingRuleResponse::from)
                .orElseThrow(() -> new ConfigurationNotFoundException("Routing rule not found: " + id));
    }
}
