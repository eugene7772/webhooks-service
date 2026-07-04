CREATE SCHEMA IF NOT EXISTS audit;

CREATE TABLE IF NOT EXISTS audit.webhook_source (
    id UUID PRIMARY KEY,
    source_key VARCHAR(128) NOT NULL UNIQUE,
    display_name VARCHAR(256) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    source_type VARCHAR(64) NOT NULL,
    auth_type VARCHAR(64) NOT NULL,
    auth_header_name VARCHAR(256),
    auth_payload_json_path VARCHAR(512),
    secret_reference VARCHAR(256),
    rate_limit_per_second INTEGER NOT NULL,
    max_payload_bytes INTEGER NOT NULL,
    external_id_json_path VARCHAR(512) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_webhook_source_rate_limit_positive CHECK (rate_limit_per_second > 0),
    CONSTRAINT chk_webhook_source_payload_positive CHECK (max_payload_bytes > 0)
);

CREATE TABLE IF NOT EXISTS audit.routing_rule (
    id UUID PRIMARY KEY,
    source_id UUID NOT NULL REFERENCES audit.webhook_source(id),
    event_type_pattern VARCHAR(256) NOT NULL,
    target_topic VARCHAR(256) NOT NULL,
    partition_key_json_path VARCHAR(512),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    priority INTEGER NOT NULL DEFAULT 100,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_routing_rule UNIQUE (source_id, event_type_pattern, target_topic)
);

CREATE TABLE IF NOT EXISTS audit.outbox_event (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(128) NOT NULL,
    aggregate_id VARCHAR(256) NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at TIMESTAMPTZ,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT chk_outbox_attempt_count_non_negative CHECK (attempt_count >= 0)
);

CREATE INDEX IF NOT EXISTS idx_webhook_source_enabled
    ON audit.webhook_source (enabled);

CREATE INDEX IF NOT EXISTS idx_routing_rule_source_enabled_priority
    ON audit.routing_rule (source_id, enabled, priority);

CREATE INDEX IF NOT EXISTS idx_outbox_event_unpublished
    ON audit.outbox_event (created_at)
    WHERE published_at IS NULL;
