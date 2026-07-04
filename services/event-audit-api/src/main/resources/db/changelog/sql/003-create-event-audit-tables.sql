CREATE TABLE IF NOT EXISTS audit.event (
    id UUID PRIMARY KEY,
    source_id UUID NOT NULL REFERENCES audit.webhook_source(id),
    external_event_id VARCHAR(512) NOT NULL,
    event_type VARCHAR(256),
    correlation_id VARCHAR(256) NOT NULL,
    occurred_at TIMESTAMPTZ,
    received_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(64) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    target_topic VARCHAR(256),
    schema_version INTEGER NOT NULL,
    payload JSONB,
    metadata JSONB,
    last_error_code VARCHAR(128),
    last_error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_event_source_external UNIQUE (source_id, external_event_id),
    CONSTRAINT chk_event_attempt_count_non_negative CHECK (attempt_count >= 0)
);

CREATE TABLE IF NOT EXISTS audit.event_processing_attempt (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES audit.event(id),
    attempt_number INTEGER NOT NULL,
    status VARCHAR(64) NOT NULL,
    consumer_group VARCHAR(256),
    consumer_instance VARCHAR(256),
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    error_type VARCHAR(128),
    error_message TEXT,
    metadata JSONB,
    CONSTRAINT uq_event_processing_attempt UNIQUE (event_id, attempt_number)
);

CREATE INDEX IF NOT EXISTS idx_event_status_received_at
    ON audit.event (status, received_at DESC);

CREATE INDEX IF NOT EXISTS idx_event_event_type_received_at
    ON audit.event (event_type, received_at DESC);

CREATE INDEX IF NOT EXISTS idx_event_correlation_id
    ON audit.event (correlation_id);

CREATE INDEX IF NOT EXISTS idx_event_source_received_at
    ON audit.event (source_id, received_at DESC);

CREATE INDEX IF NOT EXISTS idx_event_dlq
    ON audit.event (received_at DESC)
    WHERE status = 'DLQ';

CREATE INDEX IF NOT EXISTS idx_event_processing_attempt_event_id
    ON audit.event_processing_attempt (event_id, attempt_number);
