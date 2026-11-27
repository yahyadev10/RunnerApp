package com.pacepilot.onboarding.dto;

import java.time.Instant;

public record OnboardingStatusResponse(
    boolean completed,
    Instant completedAt,
    OnboardingData data
) {
}
