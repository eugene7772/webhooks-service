package ru.highload.audit.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import ru.highload.audit.domain.model.AuthType;
import ru.highload.audit.domain.model.SourceType;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "webhook_source", schema = "audit")
public class WebhookSourceEntity {

    @Id
    private UUID id;

    @Column(name = "source_key", nullable = false, unique = true)
    private String sourceKey;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(nullable = false)
    private boolean enabled;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false)
    private SourceType sourceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_type", nullable = false)
    private AuthType authType;

    @Column(name = "auth_header_name")
    private String authHeaderName;

    @Column(name = "auth_payload_json_path")
    private String authPayloadJsonPath;

    @Column(name = "secret_reference")
    private String secretReference;

    @Column(name = "rate_limit_per_second", nullable = false)
    private int rateLimitPerSecond;

    @Column(name = "max_payload_bytes", nullable = false)
    private int maxPayloadBytes;

    @Column(name = "external_id_json_path", nullable = false)
    private String externalIdJsonPath;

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

    public String getSourceKey() {
        return sourceKey;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public AuthType getAuthType() {
        return authType;
    }

    public String getAuthHeaderName() {
        return authHeaderName;
    }

    public String getAuthPayloadJsonPath() {
        return authPayloadJsonPath;
    }

    public String getSecretReference() {
        return secretReference;
    }

    public int getRateLimitPerSecond() {
        return rateLimitPerSecond;
    }

    public int getMaxPayloadBytes() {
        return maxPayloadBytes;
    }

    public String getExternalIdJsonPath() {
        return externalIdJsonPath;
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
