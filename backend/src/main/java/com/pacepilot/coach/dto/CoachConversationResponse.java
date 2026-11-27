package com.pacepilot.coach.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CoachConversationResponse(
    UUID id,
    String title,
    String language,
    Instant createdAt,
    Instant updatedAt,
    List<CoachMessageResponse> messages
) {
}
