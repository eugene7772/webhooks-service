package ru.highload.gateway.application.model;

public record DeduplicationDecision(
        boolean duplicate,
        boolean degraded,
        boolean reserved
) {

    public static DeduplicationDecision newReservation() {
        return new DeduplicationDecision(false, false, true);
    }

    public static DeduplicationDecision existingDuplicate() {
        return new DeduplicationDecision(true, false, false);
    }

    public static DeduplicationDecision degradedMode() {
        return new DeduplicationDecision(false, true, false);
    }
}
