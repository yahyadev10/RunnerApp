package com.pacepilot.workout.dto;

import com.pacepilot.workout.WorkoutSource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CompletedWorkoutResponse(
    UUID id,
    UUID clientWorkoutId,
    UUID plannedWorkoutId,
    Instant startedAt,
    Instant finishedAt,
    BigDecimal distanceKm,
    Integer durationSeconds,
    Integer avgPaceSecPerKm,
    Integer avgHeartRate,
    BigDecimal elevationGainM,
    WorkoutSource source,
    String routePolyline,
    int gpsPointCount,
    List<GpsPointResponse> gpsPoints,
    WorkoutFeedbackResponse feedback,
    Instant createdAt
) {
}
