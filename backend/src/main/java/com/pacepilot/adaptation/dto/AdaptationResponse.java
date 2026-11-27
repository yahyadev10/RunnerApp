package com.pacepilot.adaptation.dto;

import com.pacepilot.adaptation.AdaptationDecision;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record AdaptationResponse(
    UUID id,
    AdaptationDecision decision,
    String reason,
    UUID trainingPlanId,
    UUID plannedWorkoutId,
    Map<String, Object> previousState,
    Map<String, Object> updatedState,
    List<String> parametersChanged,
    String safetyConsiderations,
    Instant createdAt
) {
}
