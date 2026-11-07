package io.github.pavelvoid.linktracker.ai.service;

import java.util.Locale;

public enum Priority {
    HIGH(3),
    MEDIUM(2),
    LOW(1);

    private final int rank;

    Priority(int rank) {
        this.rank = rank;
    }

    public static Priority fromString(String value) {
        if (value == null) {
            return MEDIUM;
        }
        try {
            return Priority.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return MEDIUM;
        }
    }

    public static Priority max(Priority left, Priority right) {
        if (left == null) {
            return right == null ? MEDIUM : right;
        }
        if (right == null) {
            return left;
        }
        return left.rank >= right.rank ? left : right;
    }
}
