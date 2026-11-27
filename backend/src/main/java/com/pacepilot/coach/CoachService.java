package com.pacepilot.coach;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacepilot.coach.dto.CoachChatRequest;
import com.pacepilot.coach.dto.CoachChatResponse;
import com.pacepilot.coach.dto.CoachConversationResponse;
import com.pacepilot.coach.dto.CoachMessageResponse;
import com.pacepilot.coach.dto.CoachStatusResponse;
import com.pacepilot.coach.llm.CoachLlmClient;
import com.pacepilot.coach.llm.LlmAssistantMessage;
import com.pacepilot.coach.llm.LlmToolCall;
import com.pacepilot.coach.llm.LlmToolDefinition;
import com.pacepilot.common.error.ResourceNotFoundException;
import com.pacepilot.config.OpenAiProperties;
import com.pacepilot.user.User;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CoachService {

    private static final Logger log = LoggerFactory.getLogger(CoachService.class);
    private static final int RECENT_MESSAGE_LIMIT = 20;
    private static final int CONVERSATION_MESSAGE_LIMIT = 50;

    private final CoachConversationRepository conversationRepository;
    private final CoachMessageRepository messageRepository;
    private final CoachToolService toolService;
    private final CoachLlmClient llmClient;
    private final OpenAiProperties properties;
    private final ObjectMapper objectMapper;

    public CoachService(CoachConversationRepository conversationRepository,
                        CoachMessageRepository messageRepository,
                        CoachToolService toolService,
                        CoachLlmClient llmClient,
                        OpenAiProperties properties,
                        ObjectMapper objectMapper) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.toolService = toolService;
        this.llmClient = llmClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public CoachStatusResponse status() {
        if (!properties.isConfigured()) {
            return new CoachStatusResponse(false, properties.getModel(),
                "AI coach is not configured. Start the local Ollama service or set OPENAI_API_KEY.");
        }
        return new CoachStatusResponse(true, properties.getModel(),
            "AI coach is ready and uses your real training data.");
    }

    public CoachChatResponse chat(User user, CoachChatRequest request) {
        if (!properties.isConfigured()) {
            throw new CoachNotConfiguredException(
                "AI coach is not configured. Start the local Ollama service or set OPENAI_API_KEY.");
        }

        CoachConversation conversation = resolveConversation(user, request.conversationId());
        String language = request.language() != null ? request.language() : conversation.getLanguage();
        conversation.setLanguage(language);
        if (conversation.getTitle() == null || conversation.getTitle().isBlank()) {
            conversation.setTitle(title(request.message()));
        }
        conversationRepository.saveAndFlush(conversation);

        saveMessage(conversation, CoachRole.USER, request.message().trim(), null);

        List<CoachMessage> history = messageRepository
            .findByConversation_IdOrderByCreatedAtDesc(
                conversation.getId(), PageRequest.of(0, RECENT_MESSAGE_LIMIT));
        Collections.reverse(history);

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt(user, language)));
        for (CoachMessage message : history) {
            if (message.getRole() == CoachRole.USER || message.getRole() == CoachRole.ASSISTANT) {
                messages.add(Map.of(
                    "role", message.getRole().name().toLowerCase(),
                    "content", message.getContent()
                ));
            }
        }

        String answer = runToolLoop(user, messages);
        CoachMessage assistant = saveMessage(
            conversation, CoachRole.ASSISTANT, answer, null);
        conversation.setUpdatedAt(Instant.now());
        conversationRepository.saveAndFlush(conversation);

        return new CoachChatResponse(
            conversation.getId(),
            conversation.getTitle(),
            conversation.getLanguage(),
            assistant.getId(),
            assistant.getContent(),
            assistant.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<CoachConversationResponse> conversations(User user, int limit) {
        int safeLimit = Math.max(1, Math.min(30, limit));
        return conversationRepository
            .findByUser_IdOrderByUpdatedAtDesc(user.getId(), PageRequest.of(0, safeLimit))
            .stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public CoachConversationResponse conversation(User user, UUID conversationId) {
        CoachConversation conversation = conversationRepository
            .findByIdAndUser_Id(conversationId, user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
        return toResponse(conversation);
    }

    private CoachConversation resolveConversation(User user, UUID conversationId) {
        if (conversationId == null) {
            CoachConversation conversation = new CoachConversation();
            conversation.setUser(user);
            conversation.setLanguage("en");
            return conversation;
        }
        return conversationRepository.findByIdAndUser_Id(conversationId, user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
    }

    private CoachMessage saveMessage(CoachConversation conversation, CoachRole role,
                                     String content, String toolName) {
        CoachMessage message = new CoachMessage();
        message.setConversation(conversation);
        message.setRole(role);
        message.setContent(content);
        message.setToolName(toolName);
        return messageRepository.saveAndFlush(message);
    }

    private String runToolLoop(User user, List<Map<String, Object>> messages) {
        List<LlmToolDefinition> tools = toolService.definitions();
        int maxRounds = Math.max(1, Math.min(8, properties.getMaxToolRounds()));

        for (int round = 0; round < maxRounds; round++) {
            LlmAssistantMessage assistant = llmClient.complete(messages, tools);
            if (!assistant.hasToolCalls()) {
                String content = assistant.content() == null ? "" : assistant.content().trim();
                if (content.isEmpty()) {
                    throw new CoachUnavailableException(
                        "The AI provider returned an empty response.");
                }
                return content;
            }

            messages.add(assistantPayload(assistant));
            for (LlmToolCall call : assistant.toolCalls()) {
                Object result;
                try {
                    result = toolService.execute(user, call.name(), arguments(call));
                } catch (RuntimeException exception) {
                    log.warn("Coach tool {} failed: {}", call.name(), exception.getMessage());
                    result = Map.of(
                        "error", "The requested data could not be loaded.",
                        "tool", call.name()
                    );
                }
                messages.add(toolPayload(call.id(), result));
            }
        }
        throw new CoachUnavailableException(
            "The AI coach could not finish the request within the tool-step limit.");
    }

    private Map<String, Object> assistantPayload(LlmAssistantMessage assistant) {
        List<Map<String, Object>> calls = assistant.toolCalls().stream()
            .map(call -> Map.of(
                "id", call.id(),
                "type", "function",
                "function", Map.of(
                    "name", call.name(),
                    "arguments", call.arguments()
                )
            ))
            .toList();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("role", "assistant");
        payload.put("content", assistant.content());
        payload.put("tool_calls", calls);
        return payload;
    }

    private Map<String, Object> toolPayload(String toolCallId, Object result) {
        return Map.of(
            "role", "tool",
            "tool_call_id", toolCallId,
            "content", json(result)
        );
    }

    private Map<String, Object> arguments(LlmToolCall call) {
        try {
            if (call.arguments() == null || call.arguments().isBlank()) {
                return Map.of();
            }
            return objectMapper.readValue(call.arguments(),
                objectMapper.getTypeFactory().constructMapType(
                    LinkedHashMap.class, String.class, Object.class));
        } catch (JsonProcessingException exception) {
            return Map.of();
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            return "{\"error\":\"Result could not be serialized\"}";
        }
    }

    private String systemPrompt(User user, String language) {
        String languageInstruction = "fr".equals(language)
            ? "Respond in French."
            : "Respond in English.";
        String runnerName = user.getFullName() == null ? "the runner" : user.getFullName();
        return """
            You are PacePilot AI, a running coach embedded in a training app.
            Today is %s (UTC). You are speaking with %s.
            %s
            Use the provided tools to read the runner's real profile, plan, workouts,
            performance and recovery data before making factual claims. Never invent
            workouts, metrics, records, dates or plan changes. If data is missing, say so.
            Training calculations and plan modifications are deterministic and owned by the
            backend. Only claim that a plan was changed when the
            requestTrainingPlanAdjustment tool returned a result showing changes. Call that
            tool only when the runner explicitly asks to adapt, adjust or review the plan.
            Keep advice practical, concise and specific. Respect pain and recovery warnings.
            You are not a medical professional: do not diagnose, and recommend professional
            care for persistent or severe symptoms.
            """.formatted(LocalDate.now(ZoneOffset.UTC), runnerName, languageInstruction);
    }

    private CoachConversationResponse toResponse(CoachConversation conversation) {
        List<CoachMessage> recent = messageRepository
            .findByConversation_IdOrderByCreatedAtDesc(
                conversation.getId(), PageRequest.of(0, CONVERSATION_MESSAGE_LIMIT));
        Collections.reverse(recent);
        List<CoachMessageResponse> messages = recent.stream()
            .filter(message -> message.getRole() == CoachRole.USER
                || message.getRole() == CoachRole.ASSISTANT)
            .map(message -> new CoachMessageResponse(
                message.getId(),
                message.getRole(),
                message.getContent(),
                message.getCreatedAt()))
            .toList();
        return new CoachConversationResponse(
            conversation.getId(),
            conversation.getTitle(),
            conversation.getLanguage(),
            conversation.getCreatedAt(),
            conversation.getUpdatedAt(),
            messages
        );
    }

    private String title(String message) {
        String normalized = message.trim().replaceAll("\\s+", " ");
        return normalized.length() <= 80 ? normalized : normalized.substring(0, 77) + "...";
    }
}
