package com.pacepilot.performance.dto;

import com.pacepilot.performance.InsightTone;

public record PerformanceInsightResponse(
    String code,
    InsightTone tone,
    String title,
    String message
) {
}
