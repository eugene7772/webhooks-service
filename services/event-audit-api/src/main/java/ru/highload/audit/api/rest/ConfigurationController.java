package ru.highload.audit.api.rest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.highload.audit.api.dto.RoutingRuleResponse;
import ru.highload.audit.api.dto.WebhookSourceResponse;
import ru.highload.audit.application.usecase.ConfigurationQueryService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ConfigurationController {

    private final ConfigurationQueryService configurationQueryService;

    public ConfigurationController(ConfigurationQueryService configurationQueryService) {
        this.configurationQueryService = configurationQueryService;
    }

    @GetMapping("/sources")
    public List<WebhookSourceResponse> findSources() {
        return configurationQueryService.findSources();
    }

    @GetMapping("/sources/{id}")
    public WebhookSourceResponse getSource(@PathVariable UUID id) {
        return configurationQueryService.getSource(id);
    }

    @GetMapping("/routes")
    public List<RoutingRuleResponse> findRoutes() {
        return configurationQueryService.findRoutes();
    }

    @GetMapping("/routes/{id}")
    public RoutingRuleResponse getRoute(@PathVariable UUID id) {
        return configurationQueryService.getRoute(id);
    }
}
