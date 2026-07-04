package ru.highload.audit.api.rest;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.highload.audit.api.dto.ReplayEventResponse;
import ru.highload.audit.api.dto.WebhookEventResponse;
import ru.highload.audit.application.usecase.EventQueryService;
import ru.highload.audit.application.usecase.ReplayEventUseCase;
import ru.highload.audit.domain.model.ProcessingStatus;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/events")
public class EventController {

    private final EventQueryService eventQueryService;
    private final ReplayEventUseCase replayEventUseCase;

    public EventController(EventQueryService eventQueryService, ReplayEventUseCase replayEventUseCase) {
        this.eventQueryService = eventQueryService;
        this.replayEventUseCase = replayEventUseCase;
    }

    @GetMapping
    public Page<WebhookEventResponse> search(
            @RequestParam(required = false) String source,
            @RequestParam(required = false) ProcessingStatus status,
            @RequestParam(required = false) String externalEventId,
            @RequestParam(required = false) String correlationId,
            @PageableDefault(size = 50) Pageable pageable
    ) {
        return eventQueryService.search(source, status, externalEventId, correlationId, pageable);
    }

    @GetMapping("/{id}")
    public WebhookEventResponse get(@PathVariable UUID id) {
        return eventQueryService.get(id);
    }

    @PostMapping("/{id}/replay")
    public ReplayEventResponse replay(@PathVariable UUID id) {
        return replayEventUseCase.requestReplay(id);
    }
}
