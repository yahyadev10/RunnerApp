package com.pacepilot.performance.dto;

import java.math.BigDecimal;

public record PreviousPeriodResponse(
    int runCount,
    BigDecimal distanceKm,
    Integer avgPaceSecPerKm,
    BigDecimal distanceChangePct,
    Integer paceChangeSecPerKm
) {
}
