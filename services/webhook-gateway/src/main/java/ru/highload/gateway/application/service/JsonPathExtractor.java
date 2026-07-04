package ru.highload.gateway.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class JsonPathExtractor {

    private final ObjectMapper objectMapper;

    public JsonPathExtractor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String requiredString(String payload, String jsonPath) {
        JsonNode node = readTree(payload).at(toJsonPointer(jsonPath));
        if (node.isMissingNode() || node.isNull()) {
            throw new IllegalArgumentException("Missing JSON path: " + jsonPath);
        }
        if (node.isTextual() || node.isNumber() || node.isBoolean()) {
            return node.asText();
        }
        throw new IllegalArgumentException("JSON path must point to scalar value: " + jsonPath);
    }

    private JsonNode readTree(String payload) {
        try {
            return objectMapper.readTree(payload);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid JSON payload", exception);
        }
    }

    private String toJsonPointer(String jsonPath) {
        if (jsonPath == null || jsonPath.isBlank() || "$".equals(jsonPath)) {
            return "";
        }
        if (!jsonPath.startsWith("$.")) {
            throw new IllegalArgumentException("Only simple JSON paths are supported: " + jsonPath);
        }
        return "/" + jsonPath.substring(2).replace(".", "/");
    }
}
