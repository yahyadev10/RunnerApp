package com.pacepilot.coach;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
    private static final Pattern MARKDOWN_FENCE = Pattern.compile("^```.*$");
    private static final Pattern MARKDOWN_HEADING = Pattern.compile("^\\s{0,3}#{1,6}\\s*");
    private static final Pattern MARKDOWN_RULE = Pattern.compile("^\\s*(?:---+|___+|\\*\\*\\*+)\\s*$");
    private static final Pattern MARKDOWN_PREFIX = Pattern.compile("^\\s*(?:[-*•]\\s+|\\d+\\.\\s+)");
    private static final Pattern TEMPLATE_LABEL = Pattern.compile(
        "(?i)^\\s*(?:direct answer|key facts|details|mon avis|mon analyse|"
            + "point de vigilance|conseil pratique|récupération actuelle|"
            + "volume maîtrisé|allures cohérentes|"
            + "(?:tes|vos)(?:\\s+\\d+)?\\s+dernières\\s+(?:sorties|activités)|"
            + "côté\\s+récupération,?\\s+le\\s+signal\\s+est\\s+modéré(?:[^:]{0,60})?|"
            + "le\\s+signal\\s+est\\s+modéré(?:[^:]{0,60})?)\\s*:\\s*(.*)$");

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
                "AI coach is not configured. Set GROQ_API_KEY and restart the backend.");
        }
        return new CoachStatusResponse(true, properties.getModel(),
            "AI coach is ready and uses your real training data.");
    }

    public CoachChatResponse chat(User user, CoachChatRequest request) {
        if (!properties.isConfigured()) {
            throw new CoachNotConfiguredException(
                "AI coach is not configured. Set GROQ_API_KEY and restart the backend.");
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
                return plainCoachAnswer(content);
            }

            messages.add(assistantPayload(assistant));
            List<LlmToolCall> calls = assistant.toolCalls();
            for (int index = 0; index < calls.size(); index++) {
                LlmToolCall call = calls.get(index);
                Object result;
                if (index >= 2) {
                    result = Map.of("error", "Too many tools were requested in one step.");
                } else {
                    try {
                        result = toolService.execute(user, call.name(), arguments(call));
                    } catch (RuntimeException exception) {
                        log.warn("Coach tool {} failed: {}", call.name(), exception.getMessage());
                        result = Map.of(
                            "error", "The requested data could not be loaded.",
                            "tool", call.name()
                        );
                    }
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
            "content", compactToolResult(result)
        );
    }

    private String compactToolResult(Object result) {
        try {
            JsonNode node = objectMapper.valueToTree(result);
            pruneToolNode(node, 0);
            String compact = objectMapper.writeValueAsString(node);
            return compact.length() <= 1500
                ? compact
                : compact.substring(0, 1500) + "...[truncated]";
        } catch (JsonProcessingException exception) {
            return json(result);
        }
    }

    private void pruneToolNode(JsonNode node, int depth) {
        if (node == null || depth > 12) {
            return;
        }
        if (node.isObject()) {
            ObjectNode object = (ObjectNode) node;
            for (String field : List.of(
                "gpsPoints", "routePolyline", "instructions", "warmupInstructions",
                "mainInstructions", "cooldownInstructions", "coachingExplanation",
                "purpose", "details")) {
                object.remove(field);
            }
            Iterator<Map.Entry<String, JsonNode>> fields = object.fields();
            while (fields.hasNext()) {
                pruneToolNode(fields.next().getValue(), depth + 1);
            }
        } else if (node.isArray()) {
            ArrayNode array = (ArrayNode) node;
            while (array.size() > 8) {
                array.remove(array.size() - 1);
            }
            for (JsonNode child : array) {
                pruneToolNode(child, depth + 1);
            }
        }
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

    private static String plainCoachAnswer(String content) {
        if (content == null || content.isBlank()) {
            return "";
        }
        String text = content.replace("\r\n", "\n").replace("\r", "\n")
            .replace("**", "")
            .replace("__", "");
        List<String> paragraphs = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String rawLine : text.split("\n", -1)) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                flushParagraph(paragraphs, current);
                continue;
            }
            if (MARKDOWN_RULE.matcher(line).matches() || MARKDOWN_FENCE.matcher(line).matches()) {
                flushParagraph(paragraphs, current);
                continue;
            }
            if (MARKDOWN_HEADING.matcher(line).find()) {
                flushParagraph(paragraphs, current);
                line = MARKDOWN_HEADING.matcher(line).replaceFirst("").trim();
            }
            Matcher label = TEMPLATE_LABEL.matcher(line);
            if (label.matches()) {
                String rest = label.group(1).trim();
                if (!rest.matches("(?i)(modéré|modérée|moderee|moderate|élevée|elevee|haute|faible|"
                    + "ready|caution|recover|unknown|high|low)")) {
                    line = rest.isEmpty() ? rest
                        : Character.toUpperCase(rest.charAt(0)) + rest.substring(1);
                } else {
                    line = "";
                }
            } else {
                line = MARKDOWN_PREFIX.matcher(line).replaceFirst("").trim();
            }
            if (line.isEmpty()) {
                continue;
            }
            if (current.length() > 0) {
                current.append(' ');
            }
            current.append(line);
        }
        flushParagraph(paragraphs, current);
        return String.join("\n\n", paragraphs);
    }

    private static void flushParagraph(List<String> paragraphs, StringBuilder current) {
        String value = current.toString().trim();
        if (!value.isEmpty()) {
            paragraphs.add(value);
        }
        current.setLength(0);
    }

    private String systemPrompt(User user, String language) {
        String languageInstruction = "fr".equals(language)
            ? "Respond in French, like a calm and experienced running coach speaking to this runner in chat."
            : "Respond in English, like a calm and experienced running coach speaking to this runner in chat.";
        String runnerName = user.getFullName() == null ? "the runner" : user.getFullName();
        return """
            You are PacePilot AI, a running coach embedded in a training app.
            Today is %s (UTC). You are speaking with %s.
            %s

            Sound like a real person, not a report generator. Write natural prose in short
            paragraphs. Adapt the opening and transitions to the exact question instead of
            using prefabricated sections. Match the length to the question: a simple question
            gets a short direct answer; a recap or analysis gets a few flowing paragraphs; a
            comparison explains the differences in sentences, not rows. Prefer two or three
            short paragraphs and fewer than 180 words unless the runner asks for detail.

            Do not use Markdown or decorative formatting. Specifically: no # headings, no
            **bold**, no bullet lists, no numbered lists, no --- separators, no tables, no
            code fences, and no label prefixes followed by a colon. Never open with canned
            labels such as "Tes dernières activités", "Voici tes dernières activités",
            "Tes trois dernières sorties", "Mon avis", "Mon analyse", "Point de vigilance",
            "Conseil pratique", "Côté récupération, le signal est modéré", "Récupération
            actuelle : MODÉRÉE", "Volume maîtrisé" or "Allures cohérentes". Start with the
            answer itself, in a sentence that reacts to what was asked. Do not turn every
            statistic into a formatted block. Weave distances, durations, paces, heart rate,
            RPE, fatigue and recovery naturally into the sentences when they matter.

            Use the provided tools to read the runner's real profile, plan, workouts,
            performance and recovery data before making factual claims. Never invent
            workouts, metrics, records, dates or plan changes. If data is missing, say so
            briefly and naturally. The training plan is generated by PacePilot's dedicated
            plan generator from the runner's real data; do not invent a different plan in chat.
            Only claim that a plan was changed when the requestTrainingPlanAdjustment tool
            returned a result showing changes. Call
            that tool only when the runner explicitly asks to adapt, adjust or review the plan.

            Respect pain, fatigue and recovery warnings. Keep safety advice warm, specific and
            brief. You are not a medical professional: do not diagnose, and recommend
            professional care for persistent or severe symptoms. Never mention tools, JSON,
            fields, data structures or that you are an AI.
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
