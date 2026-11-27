package com.pacepilot.workout.dto;

import com.pacepilot.workout.WorkoutSource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CompletedWorkoutRequest(
    @NotNull
    UUID clientWorkoutId,

    UUID plannedWorkoutId,

    @NotNull
    Instant startedAt,

    @NotNull
    Instant finishedAt,

    @NotNull @DecimalMin("0.001") @DecimalMax("1000.0")
    BigDecimal distanceKm,

    @NotNull @Min(1) @Max(172800)
    Integer durationSeconds,

    @Min(30) @Max(250)
    Integer avgHeartRate,

    @DecimalMin("0.0") @DecimalMax("30000.0")
    BigDecimal elevationGainM,

    @NotNull
    WorkoutSource source,

    @Size(max = 200000)
    String routePolyline,

    @Size(max = 50000)
    List<@Valid GpsPointRequest> gpsPoints
) {
}
