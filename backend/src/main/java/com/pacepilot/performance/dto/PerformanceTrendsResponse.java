package com.pacepilot.performance.dto;

import com.pacepilot.performance.TrendGranularity;
import java.time.LocalDate;
import java.util.List;

public record PerformanceTrendsResponse(
    String range,
    LocalDate from,
    LocalDate to,
    TrendGranularity granularity,
    List<TrendPointResponse> points
) {
}
