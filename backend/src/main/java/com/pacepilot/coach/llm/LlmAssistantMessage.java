package com.pacepilot.coach.llm;

import java.util.List;

public record LlmAssistantMessage(
    String content,
    List<LlmToolCall> toolCalls
) {
    public boolean hasToolCalls() {
        return toolCalls != null && !toolCalls.isEmpty();
    }
}
