package com.pacepilot.coach.dto;

public record CoachStatusResponse(
    boolean configured,
    String model,
    String message
) {
}
