package com.pacepilot.coach.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacepilot.coach.CoachNotConfiguredException;
import com.pacepilot.coach.CoachUnavailableException;
import com.pacepilot.config.OpenAiProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class OpenAiCoachClient implements CoachLlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCoachClient.class);

    private final OpenAiProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiCoachClient(OpenAiProperties properties, ObjectMapper objectMapper,
                             RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = restClientBuilder.build();
    }

    @Override
    public LlmAssistantMessage complete(List<Map<String, Object>> messages,
                                        List<LlmToolDefinition> tools) {
        if (!properties.isConfigured()) {
            throw new CoachNotConfiguredException(
                "AI coach is not configured. Set GROQ_API_KEY and restart the backend.");
        }

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", properties.getModel());
        request.put("messages", messages);
        request.put("temperature", properties.getTemperature());
        request.put("max_tokens", properties.getMaxTokens());
        if (tools != null && !tools.isEmpty()) {
            request.put("tools", tools.stream().map(this::toToolPayload).toList());
        }

        String requestBody;
        try {
            requestBody = objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException exception) {
            throw new CoachUnavailableException("The AI provider request could not be serialized.",
                exception);
        }

        for (int attempt = 1; attempt <= 6; attempt++) {
            try {
                return parse(callProvider(requestBody));
            } catch (RestClientResponseException exception) {
                int status = exception.getStatusCode().value();
                log.warn("AI provider request failed with status {} body {}", status,
                    exception.getResponseBodyAsString());
                if (status == 429 && attempt < 6) {
                    try {
                        Thread.sleep(15000L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                    continue;
                }
                if (status == 401 || status == 403) {
                    throw new CoachUnavailableException(
                        "Groq rejected the credentials. Check GROQ_API_KEY and restart the backend.");
                }
                if (status == 404) {
                    throw new CoachUnavailableException(
                        "The configured Groq model is unavailable. Check GROQ_MODEL and retry.");
                }
                if (status == 429) {
                    throw new CoachUnavailableException(
                        "Groq is rate limiting requests. Try again shortly.");
                }
                throw new CoachUnavailableException(
                    "Groq returned HTTP " + status + ".", exception);
            } catch (ResourceAccessException exception) {
                throw new CoachUnavailableException(
                    "Groq is unreachable. Check network access and GROQ_BASE_URL.",
                    exception);
            } catch (CoachUnavailableException exception) {
                throw exception;
            } catch (RuntimeException exception) {
                throw new CoachUnavailableException("The AI provider response could not be read.",
                    exception);
            }
        }
        throw new CoachUnavailableException("The AI provider could not be reached.");
    }

    private String callProvider(String requestBody) {
        return restClient.post()
            .uri(baseUrl() + "/chat/completions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getApiKey())
            .contentType(MediaType.APPLICATION_JSON)
            .body(requestBody)
            .retrieve()
            .body(String.class);
    }

    private Map<String, Object> toToolPayload(LlmToolDefinition tool) {
        Map<String, Object> function = new LinkedHashMap<>();
        function.put("name", tool.name());
        function.put("description", tool.description());
        function.put("parameters", tool.parameters());
        return Map.of("type", "function", "function", function);
    }

    private LlmAssistantMessage parse(String raw) {
        try {
            JsonNode root = objectMapper.readTree(raw == null ? "{}" : raw);
            JsonNode message = root.path("choices").path(0).path("message");
            if (message.isMissingNode() || message.isNull()) {
                throw new CoachUnavailableException(
                    "The AI provider returned no assistant message.");
            }
            JsonNode contentNode = message.get("content");
            String content = contentNode == null || contentNode.isNull()
                ? null
                : contentNode.asText();
            List<LlmToolCall> toolCalls = new ArrayList<>();
            JsonNode calls = message.get("tool_calls");
            if (calls != null && calls.isArray()) {
                for (int index = 0; index < calls.size(); index++) {
                    JsonNode call = calls.get(index);
                    JsonNode function = call.path("function");
                    JsonNode argumentsNode = function.get("arguments");
                    String arguments = argumentsNode == null || argumentsNode.isNull()
                        ? "{}"
                        : argumentsNode.isTextual() ? argumentsNode.asText() : argumentsNode.toString();
                    String toolCallId = call.path("id").asText();
                    if (toolCallId.isBlank()) {
                        toolCallId = "call_" + index;
                    }
                    toolCalls.add(new LlmToolCall(
                        toolCallId,
                        function.path("name").asText(),
                        arguments
                    ));
                }
            }
            return new LlmAssistantMessage(content, toolCalls);
        } catch (CoachUnavailableException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new CoachUnavailableException("The AI provider response was malformed.",
                exception);
        }
    }

    private String baseUrl() {
        String baseUrl = properties.getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return "https://api.groq.com/openai/v1";
        }
        return baseUrl.endsWith("/")
            ? baseUrl.substring(0, baseUrl.length() - 1)
            : baseUrl;
    }
}
