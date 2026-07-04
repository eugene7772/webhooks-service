package ru.highload.audit.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ru.highload.audit.domain.model.ProcessingStatus;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "event", schema = "audit")
public class WebhookEventEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_id", nullable = false)
    private WebhookSourceEntity source;

    @Column(name = "external_event_id", nullable = false)
    private String externalEventId;

    @Column(name = "event_type")
    private String eventType;

    @Column(name = "correlation_id", nullable = false)
    private String correlationId;

    @Column(name = "occurred_at")
    private Instant occurredAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProcessingStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "target_topic")
    private String targetTopic;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String payload;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String metadata;

    @Column(name = "last_error_code")
    private String lastErrorCode;

    @Column(name = "last_error_message")
    private String lastErrorMessage;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected WebhookEventEntity() {
    }

    public WebhookEventEntity(
            UUID id,
            WebhookSourceEntity source,
            String externalEventId,
            String eventType,
            String correlationId,
            Instant occurredAt,
            Instant receivedAt,
            ProcessingStatus status,
            int schemaVersion,
            String payload,
            String metadata
    ) {
        this.id = id;
        this.source = source;
        this.externalEventId = externalEventId;
        this.eventType = eventType;
        this.correlationId = correlationId;
        this.occurredAt = occurredAt;
        this.receivedAt = receivedAt;
        this.status = status;
        this.schemaVersion = schemaVersion;
        this.payload = payload;
        this.metadata = metadata;
    }

    public void applyStatus(ProcessingStatus status, Instant receivedAt, String eventType, String payload, String metadata) {
        this.status = status;
        this.receivedAt = receivedAt;
        if (eventType != null && !eventType.isBlank()) {
            this.eventType = eventType;
        }
        if (payload != null && !payload.isBlank()) {
            this.payload = payload;
        }
        this.metadata = metadata;
    }

    public UUID getId() {
        return id;
    }

    public WebhookSourceEntity getSource() {
        return source;
    }

    public String getExternalEventId() {
        return externalEventId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public ProcessingStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public String getTargetTopic() {
        return targetTopic;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public String getPayload() {
        return payload;
    }

    public String getMetadata() {
        return metadata;
    }

    public String getLastErrorCode() {
        return lastErrorCode;
    }

    public String getLastErrorMessage() {
        return lastErrorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }
}
