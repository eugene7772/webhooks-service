package ru.highload.router.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class JsonPathExtractor {

    private final ObjectMapper objectMapper;

    public JsonPathExtractor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String optionalString(String payload, String jsonPath) {
        if (jsonPath == null || jsonPath.isBlank()) {
            return null;
        }
        JsonNode node = readTree(payload).at(toJsonPointer(jsonPath));
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        if (node.isTextual() || node.isNumber() || node.isBoolean()) {
            return node.asText();
        }
        return node.toString();
    }

    public String requiredString(String payload, String jsonPath) {
        String value = optionalString(payload, jsonPath);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing JSON path: " + jsonPath);
        }
        return value;
    }

    private JsonNode readTree(String payload) {
        try {
            return objectMapper.readTree(payload);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid JSON payload", exception);
        }
    }

    private String toJsonPointer(String jsonPath) {
        if ("$".equals(jsonPath)) {
            return "";
        }
        if (!jsonPath.startsWith("$.")) {
            throw new IllegalArgumentException("Only simple JSON paths are supported: " + jsonPath);
        }
        return "/" + jsonPath.substring(2).replace(".", "/");
    }
}
