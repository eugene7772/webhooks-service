package ru.highload.audit.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WebhookSourceRepository extends JpaRepository<WebhookSourceEntity, UUID> {

    Optional<WebhookSourceEntity> findBySourceKey(String sourceKey);
}
