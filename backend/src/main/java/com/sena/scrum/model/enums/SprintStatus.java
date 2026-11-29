package com.sena.scrum.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum SprintStatus {
    PLANNED,
    PLANNING,
    ACTIVE,
    COMPLETED,
    CLOSED;

    @JsonValue
    public String toValue() {
        if (this == PLANNED || this == PLANNING) {
            return "PLANNING";
        }
        if (this == COMPLETED || this == CLOSED) {
            return "CLOSED";
        }
        return "ACTIVE";
    }

    @JsonCreator
    public static SprintStatus fromValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String upper = value.trim().toUpperCase();
        if ("CLOSED".equals(upper) || "COMPLETED".equals(upper)) {
            return CLOSED;
        }
        if ("PLANNING".equals(upper) || "PLANNED".equals(upper)) {
            return PLANNING;
        }
        if ("ACTIVE".equals(upper)) {
            return ACTIVE;
        }
        return SprintStatus.valueOf(upper);
    }
}
