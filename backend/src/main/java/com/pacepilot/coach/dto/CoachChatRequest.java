package com.pacepilot.coach.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CoachChatRequest(
    @NotBlank @Size(max = 4000) String message,
    UUID conversationId,
    @Pattern(regexp = "^(en|fr)$", message = "Language must be en or fr") String language
) {
}
