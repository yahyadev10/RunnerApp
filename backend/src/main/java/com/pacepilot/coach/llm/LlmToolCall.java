package com.pacepilot.coach.llm;

public record LlmToolCall(
    String id,
    String name,
    String arguments
) {
}
