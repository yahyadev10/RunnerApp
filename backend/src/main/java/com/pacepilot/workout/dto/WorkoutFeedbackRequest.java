package com.pacepilot.workout.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record WorkoutFeedbackRequest(
    @NotNull @Min(1) @Max(10)
    Integer rpe,

    @Min(1) @Max(10)
    Integer tiredness,

    @Min(1) @Max(10)
    Integer recovery,

    Boolean pain,

    @Size(max = 1000)
    String painDetails,

    @Size(max = 4000)
    String comments
) {
}
