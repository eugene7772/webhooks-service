package ru.highload.router.application.service;

import org.springframework.stereotype.Component;
import ru.highload.router.application.model.NormalizedEvent;
import ru.highload.router.application.model.RawWebhookEvent;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class TelegramNormalizer {

    private static final String SOURCE_TYPE = "TELEGRAM";
    private static final String EVENT_TYPE = "telegram.update";

    private final JsonPathExtractor jsonPathExtractor;

    public TelegramNormalizer(JsonPathExtractor jsonPathExtractor) {
        this.jsonPathExtractor = jsonPathExtractor;
    }

    public boolean supports(RawWebhookEvent event) {
        return SOURCE_TYPE.equals(event.sourceType());
    }

    public NormalizedEvent normalize(RawWebhookEvent event) {
        String updateKind = updateKind(event.payload());
        String aggregateId = aggregateId(event.payload(), updateKind);
        Instant occurredAt = occurredAt(event.payload(), updateKind);

        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("sourceType", event.sourceType());
        metadata.put("normalizer", "TelegramNormalizer");
        metadata.put("telegramUpdateKind", updateKind);

        return new NormalizedEvent(
                event.eventId(),
                event.sourceType(),
                event.sourceKey(),
                event.externalEventId(),
                EVENT_TYPE,
                occurredAt,
                event.receivedAt(),
                event.correlationId(),
                aggregateId,
                event.payload(),
                metadata,
                event.schemaVersion()
        );
    }

    private String updateKind(String payload) {
        if (jsonPathExtractor.optionalString(payload, "$.message") != null) {
            return "message";
        }
        if (jsonPathExtractor.optionalString(payload, "$.edited_message") != null) {
            return "edited_message";
        }
        if (jsonPathExtractor.optionalString(payload, "$.callback_query") != null) {
            return "callback_query";
        }
        if (jsonPathExtractor.optionalString(payload, "$.my_chat_member") != null) {
            return "my_chat_member";
        }
        if (jsonPathExtractor.optionalString(payload, "$.chat_member") != null) {
            return "chat_member";
        }
        return "unknown";
    }

    private String aggregateId(String payload, String updateKind) {
        String chatId = switch (updateKind) {
            case "message" -> jsonPathExtractor.optionalString(payload, "$.message.chat.id");
            case "edited_message" -> jsonPathExtractor.optionalString(payload, "$.edited_message.chat.id");
            case "callback_query" -> jsonPathExtractor.optionalString(payload, "$.callback_query.message.chat.id");
            case "my_chat_member" -> jsonPathExtractor.optionalString(payload, "$.my_chat_member.chat.id");
            case "chat_member" -> jsonPathExtractor.optionalString(payload, "$.chat_member.chat.id");
            default -> null;
        };
        if (chatId != null && !chatId.isBlank()) {
            return chatId;
        }
        return jsonPathExtractor.requiredString(payload, "$.update_id");
    }

    private Instant occurredAt(String payload, String updateKind) {
        String epochSeconds = switch (updateKind) {
            case "message" -> jsonPathExtractor.optionalString(payload, "$.message.date");
            case "edited_message" -> jsonPathExtractor.optionalString(payload, "$.edited_message.edit_date");
            case "callback_query" -> jsonPathExtractor.optionalString(payload, "$.callback_query.message.date");
            default -> null;
        };
        if (epochSeconds == null || epochSeconds.isBlank()) {
            return null;
        }
        return Instant.ofEpochSecond(Long.parseLong(epochSeconds));
    }
}
