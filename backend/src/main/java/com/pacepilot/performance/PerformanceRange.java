package com.pacepilot.performance;

import java.time.LocalDate;
import java.util.Locale;

public enum PerformanceRange {
    SEVEN_DAYS("7D", 7),
    THIRTY_DAYS("30D", 30),
    THREE_MONTHS("3M", 90),
    SIX_MONTHS("6M", 180),
    ALL_TIME("ALL", null);

    private final String apiValue;
    private final Integer days;

    PerformanceRange(String apiValue, Integer days) {
        this.apiValue = apiValue;
        this.days = days;
    }

    public String apiValue() {
        return apiValue;
    }

    public boolean isAllTime() {
        return days == null;
    }

    public LocalDate startDate(LocalDate today) {
        return days == null ? null : today.minusDays(days - 1L);
    }

    public static PerformanceRange from(String value) {
        if (value == null || value.isBlank()) {
            return THIRTY_DAYS;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (PerformanceRange range : values()) {
            if (range.apiValue.equals(normalized)) {
                return range;
            }
        }
        throw new IllegalArgumentException(
            "Unsupported range. Use one of 7D, 30D, 3M, 6M or ALL");
    }
}
