package ru.highload.audit.application.usecase;

import jakarta.persistence.criteria.Join;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.highload.audit.api.dto.WebhookEventResponse;
import ru.highload.audit.domain.model.ProcessingStatus;
import ru.highload.audit.infrastructure.persistence.WebhookEventEntity;
import ru.highload.audit.infrastructure.persistence.WebhookEventRepository;
import ru.highload.audit.infrastructure.persistence.WebhookSourceEntity;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class EventQueryService {

    private final WebhookEventRepository eventRepository;

    public EventQueryService(WebhookEventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    public Page<WebhookEventResponse> search(
            String sourceKey,
            ProcessingStatus status,
            String externalEventId,
            String correlationId,
            Pageable pageable
    ) {
        return eventRepository.findAll(specification(sourceKey, status, externalEventId, correlationId), pageable)
                .map(WebhookEventResponse::from);
    }

    public WebhookEventResponse get(UUID id) {
        return eventRepository.findWithSourceById(id)
                .map(WebhookEventResponse::from)
                .orElseThrow(() -> new ConfigurationNotFoundException("Event not found: " + id));
    }

    private Specification<WebhookEventEntity> specification(
            String sourceKey,
            ProcessingStatus status,
            String externalEventId,
            String correlationId
    ) {
        return (root, query, cb) -> {
            query.distinct(true);
            var predicate = cb.conjunction();
            if (sourceKey != null && !sourceKey.isBlank()) {
                Join<WebhookEventEntity, WebhookSourceEntity> source = root.join("source");
                predicate = cb.and(predicate, cb.equal(source.get("sourceKey"), sourceKey));
            }
            if (status != null) {
                predicate = cb.and(predicate, cb.equal(root.get("status"), status));
            }
            if (externalEventId != null && !externalEventId.isBlank()) {
                predicate = cb.and(predicate, cb.equal(root.get("externalEventId"), externalEventId));
            }
            if (correlationId != null && !correlationId.isBlank()) {
                predicate = cb.and(predicate, cb.equal(root.get("correlationId"), correlationId));
            }
            return predicate;
        };
    }
}
