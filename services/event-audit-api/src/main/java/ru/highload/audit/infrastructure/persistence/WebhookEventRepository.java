package ru.highload.audit.infrastructure.persistence;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface WebhookEventRepository extends JpaRepository<WebhookEventEntity, UUID>, JpaSpecificationExecutor<WebhookEventEntity> {

    @EntityGraph(attributePaths = "source")
    Optional<WebhookEventEntity> findWithSourceById(UUID id);

    Optional<WebhookEventEntity> findBySourceIdAndExternalEventId(UUID sourceId, String externalEventId);
}
