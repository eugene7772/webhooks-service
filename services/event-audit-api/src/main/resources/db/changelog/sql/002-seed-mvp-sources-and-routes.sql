INSERT INTO audit.webhook_source (
    id,
    source_key,
    display_name,
    enabled,
    source_type,
    auth_type,
    auth_header_name,
    auth_payload_json_path,
    secret_reference,
    rate_limit_per_second,
    max_payload_bytes,
    external_id_json_path
) VALUES (
    '11111111-1111-4111-8111-111111111111',
    'generic-dev',
    'Generic Dev Source',
    TRUE,
    'GENERIC',
    'API_KEY',
    'X-API-Key',
    NULL,
    'GENERIC_DEV_API_KEY',
    100,
    1048576,
    '$.externalEventId'
), (
    '22222222-2222-4222-8222-222222222222',
    'telegram-prod',
    'Telegram Production Bot',
    TRUE,
    'TELEGRAM',
    'CUSTOM_HEADER',
    'X-Telegram-Bot-Api-Secret-Token',
    NULL,
    'TELEGRAM_PROD_WEBHOOK_SECRET',
    300,
    1048576,
    '$.update_id'
)
ON CONFLICT (source_key) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    enabled = EXCLUDED.enabled,
    source_type = EXCLUDED.source_type,
    auth_type = EXCLUDED.auth_type,
    auth_header_name = EXCLUDED.auth_header_name,
    auth_payload_json_path = EXCLUDED.auth_payload_json_path,
    secret_reference = EXCLUDED.secret_reference,
    rate_limit_per_second = EXCLUDED.rate_limit_per_second,
    max_payload_bytes = EXCLUDED.max_payload_bytes,
    external_id_json_path = EXCLUDED.external_id_json_path,
    updated_at = NOW();

INSERT INTO audit.routing_rule (
    id,
    source_id,
    event_type_pattern,
    target_topic,
    partition_key_json_path,
    enabled,
    priority
) VALUES (
    '33333333-3333-4333-8333-333333333333',
    '11111111-1111-4111-8111-111111111111',
    'test.*',
    'generic_events-dev1',
    '$.aggregateId',
    TRUE,
    100
), (
    '44444444-4444-4444-8444-444444444444',
    '22222222-2222-4222-8222-222222222222',
    'telegram.update',
    'tg_updates-dev1',
    '$.message.chat.id',
    TRUE,
    100
)
ON CONFLICT (source_id, event_type_pattern, target_topic) DO UPDATE SET
    partition_key_json_path = EXCLUDED.partition_key_json_path,
    enabled = EXCLUDED.enabled,
    priority = EXCLUDED.priority,
    updated_at = NOW();
