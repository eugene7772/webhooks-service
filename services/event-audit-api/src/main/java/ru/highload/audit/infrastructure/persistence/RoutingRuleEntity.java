package ru.highload.audit.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "routing_rule", schema = "audit")
public class RoutingRuleEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_id", nullable = false)
    private WebhookSourceEntity source;

    @Column(name = "event_type_pattern", nullable = false)
    private String eventTypePattern;

    @Column(name = "target_topic", nullable = false)
    private String targetTopic;

    @Column(name = "partition_key_json_path")
    private String partitionKeyJsonPath;

    @Column(nullable = false)
    private boolean enabled;

    @Column(nullable = false)
    private int priority;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    public UUID getId() {
        return id;
    }

    public WebhookSourceEntity getSource() {
        return source;
    }

    public String getEventTypePattern() {
        return eventTypePattern;
    }

    public String getTargetTopic() {
        return targetTopic;
    }

    public String getPartitionKeyJsonPath() {
        return partitionKeyJsonPath;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getPriority() {
        return priority;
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
