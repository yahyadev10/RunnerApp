package com.pacepilot.adaptation.engine;

import com.pacepilot.adaptation.AdaptationDecision;

public record AdaptationResult(
    AdaptationDecision decision,
    String reason,
    String safetyConsiderations
) {
}
