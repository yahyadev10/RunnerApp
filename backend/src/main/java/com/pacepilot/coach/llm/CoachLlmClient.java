package com.pacepilot.coach.llm;

import java.util.List;
import java.util.Map;

public interface CoachLlmClient {

    LlmAssistantMessage complete(List<Map<String, Object>> messages,
                                 List<LlmToolDefinition> tools);
}
