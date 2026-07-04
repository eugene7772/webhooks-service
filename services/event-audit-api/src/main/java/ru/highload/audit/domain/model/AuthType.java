package ru.highload.audit.domain.model;

public enum AuthType {
    NONE,
    API_KEY,
    CUSTOM_HEADER,
    PAYLOAD_SECRET,
    JWT,
    HMAC
}
