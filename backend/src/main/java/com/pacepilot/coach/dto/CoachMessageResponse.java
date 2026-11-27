package com.pacepilot.coach.dto;

import com.pacepilot.coach.CoachRole;
import java.time.Instant;
import java.util.UUID;

public record CoachMessageResponse(
    UUID id,
    CoachRole role,
    String content,
    Instant createdAt
) {
}
