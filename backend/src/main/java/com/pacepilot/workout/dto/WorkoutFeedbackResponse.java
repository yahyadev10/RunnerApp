package com.pacepilot.workout.dto;

import java.time.Instant;
import java.util.UUID;

public record WorkoutFeedbackResponse(
    UUID id,
    Integer rpe,
    Integer tiredness,
    Integer recovery,
    Boolean pain,
    String painDetails,
    String comments,
    Instant createdAt,
    Instant updatedAt
) {
}
