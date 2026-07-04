package ru.highload.audit.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EventProcessingAttemptRepository extends JpaRepository<EventProcessingAttemptEntity, UUID> {

    List<EventProcessingAttemptEntity> findByEventIdOrderByAttemptNumberAsc(UUID eventId);
}
