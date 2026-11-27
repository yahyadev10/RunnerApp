package com.pacepilot.coach.dto;

import java.time.Instant;
import java.util.UUID;

public record CoachChatResponse(
    UUID conversationId,
    String title,
    String language,
    UUID messageId,
    String content,
    Instant createdAt
) {
}
