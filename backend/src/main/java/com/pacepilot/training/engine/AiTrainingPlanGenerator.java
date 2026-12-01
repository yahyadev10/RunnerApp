package com.pacepilot.training.engine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacepilot.coach.CoachUnavailableException;
import com.pacepilot.coach.llm.CoachLlmClient;
import com.pacepilot.coach.llm.LlmAssistantMessage;
import com.pacepilot.config.OpenAiProperties;
import com.pacepilot.onboarding.ObjectiveType;
import com.pacepilot.training.TrainingPhase;
import com.pacepilot.training.WorkoutIntensity;
import com.pacepilot.training.WorkoutType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AiTrainingPlanGenerator {

    private static final Logger log = LoggerFactory.getLogger(AiTrainingPlanGenerator.class);
    private static final int MIN_WEEKS = 1;
    private static final int HARD_MAX_WEEKS = 12;

    private final CoachLlmClient llmClient;
    private final ObjectMapper objectMapper;
    private final OpenAiProperties properties;

    public AiTrainingPlanGenerator(CoachLlmClient llmClient, ObjectMapper objectMapper,
                                   OpenAiProperties properties) {
        this.llmClient = llmClient;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public GeneratedPlan generate(RunnerPlanInput input, LocalDate today, String language,
                                  Map<String, Object> runnerContext) {
        int horizonWeeks = Math.max(MIN_WEEKS,
            Math.min(HARD_MAX_WEEKS, Math.max(1, properties.getPlanHorizonWeeks())));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("today", today.toString());
        payload.put("language", language == null || language.isBlank() ? "en" : language);
        payload.put("maxWeeks", horizonWeeks);
        List<Map<String, Object>> weekWindows = new ArrayList<>();
        for (int index = 0; index < horizonWeeks; index++) {
            LocalDate weekStart = today.plusWeeks(index);
            weekWindows.add(Map.of(
                "weekNumber", index + 1,
                "startDate", weekStart.toString(),
                "endDate", weekStart.plusDays(6).toString()
            ));
        }
        payload.put("weekWindows", weekWindows);
        payload.put("allowedObjectives", Arrays.stream(ObjectiveType.values())
            .map(Enum::name).toList());
        payload.put("allowedPhases", Arrays.stream(TrainingPhase.values())
            .map(Enum::name).toList());
        payload.put("allowedWorkoutTypes", Arrays.stream(WorkoutType.values())
            .map(Enum::name).toList());
        payload.put("allowedIntensities", Arrays.stream(WorkoutIntensity.values())
            .map(Enum::name).toList());
        payload.put("runner", runnerContext);

        String contextJson;
        try {
            contextJson = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new CoachUnavailableException(
                "The training-plan context could not be serialized.", exception);
        }

        List<Map<String, Object>> messages = List.of(
            Map.of("role", "system", "content", systemPrompt()),
            Map.of("role", "user", "content",
                "Generate the training-plan JSON from this context. Return JSON only.\n"
                    + contextJson)
        );

        LlmAssistantMessage response = llmClient.complete(messages, List.of());
        if (response == null || response.content() == null || response.content().isBlank()) {
            throw new CoachUnavailableException(
                "Groq returned no training plan. Try generating the plan again.");
        }
        try {
            return parse(extractJson(response.content()), input, today, horizonWeeks);
        } catch (CoachUnavailableException exception) {
            log.warn("AI plan parse failed after {} characters; the completion may be truncated.",
                response.content().length());
            throw exception;
        }
    }

    private String systemPrompt() {
        return """
            You are PacePilot AI's running-plan generator. You are the only source of the
            training-plan content. The backend only validates and stores your JSON.

            Build the next training block from the runner's real profile, goals, availability,
            personal records, recent completed workouts, feedback and performance summary.
            Adapt volume, intensity, session types and paces to recent performance and recovery.
            Respect pain, fatigue, recovery, available training days and max session duration.
            If pain is reported, avoid hard sessions and reduce load.

            Generate between 1 and maxWeeks weeks. If the target race date is inside the block,
            include the race on the exact race date. If the race is later, build the next block
            and do not invent a race.

            Return exactly one JSON object. No markdown, no code fences, no commentary.

            JSON shape:
            {
              "objectiveType": "RACE_10K",
              "startDate": "2026-01-05",
              "totalWeeks": 4,
              "weeks": [
                {
                  "weekNumber": 1,
                  "phase": "BASE_BUILDING",
                  "targetDistanceKm": 28.5,
                  "targetSessions": 4,
                  "workouts": [
                    {
                      "scheduledDate": "2026-01-05",
                      "workoutType": "EASY_RUN",
                      "plannedDistanceKm": 6.0,
                      "estimatedDurationSeconds": 2100,
                      "targetPaceMinSecPerKm": 360,
                      "targetPaceMaxSecPerKm": 390,
                      "intensity": "EASY",
                      "warmupInstructions": "10 min easy jog and dynamic drills.",
                      "mainInstructions": "Run 6 km at a comfortable conversational effort.",
                      "recoveryIntervals": "",
                      "cooldownInstructions": "5 min easy jog and stretching.",
                      "purpose": "Build aerobic endurance without adding unnecessary fatigue.",
                      "coachingExplanation": "This easy volume supports recovery and weekly consistency."
                    }
                  ]
                }
              ]
            }

            Rules:
            - startDate must equal today.
            - totalWeeks must equal the number of weeks and must be between 1 and maxWeeks.
            - Use the exact startDate and endDate values from weekWindows. If you return fewer
              weeks than maxWeeks, use the first N weekWindows.
            - Each week must contain exactly 7 workouts, one for every date in that weekWindow.
              Do not align weeks to Monday unless the provided weekWindow starts on Monday.
            - scheduledDate must use ISO yyyy-MM-dd and fall inside its weekWindow.
            - weekNumber must be sequential starting at 1.
            - phase must be one of allowedPhases.
            - workoutType must be one of allowedWorkoutTypes.
            - intensity must be one of allowedIntensities.
            - REST_DAY must use intensity REST and may omit distance, pace and duration.
            - Running workouts need plannedDistanceKm, estimatedDurationSeconds,
              targetPaceMinSecPerKm and targetPaceMaxSecPerKm. Max pace must be >= min pace.
            - Write every instruction, purpose and explanation in the requested language.
            - Keep each text field to 20 words or fewer and return compact JSON.
            - Use recent performance, feedback and personal records to choose realistic paces.
            - Do not repeat the same generic wording every week; explain the weekly purpose.
            """;
    }

    private GeneratedPlan parse(String json, RunnerPlanInput input, LocalDate today,
                                int horizonWeeks) {
        JsonNode root = readObject(json);
        ObjectiveType objectiveType = objectiveType(root, input);
        LocalDate startDate = today;
        JsonNode weeksNode = root.get("weeks");
        if (weeksNode == null || !weeksNode.isArray() || weeksNode.isEmpty()) {
            throw invalid("The plan must contain a non-empty weeks array.");
        }
        if (weeksNode.size() > horizonWeeks) {
            throw invalid("The plan exceeds the configured horizon of " + horizonWeeks + " weeks.");
        }

        List<GeneratedPlan.GeneratedWeek> weeks = new ArrayList<>();
        for (int index = 0; index < weeksNode.size(); index++) {
            JsonNode weekNode = weeksNode.get(index);
            if (weekNode == null || !weekNode.isObject()) {
                throw invalid("Week " + (index + 1) + " is not a JSON object.");
            }
            int weekNumber = index + 1;
            LocalDate weekStart = startDate.plusWeeks(index);
            LocalDate weekEnd = weekStart.plusDays(6);
            TrainingPhase phase = enumValue(TrainingPhase.class, weekNode, "phase");
            List<GeneratedPlan.GeneratedWorkout> workouts =
                workouts(weekNode.get("workouts"), weekStart, weekEnd, weekNumber);
            BigDecimal targetDistance = workouts.stream()
                .map(GeneratedPlan.GeneratedWorkout::plannedDistanceKm)
                .filter(value -> value != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(1, RoundingMode.HALF_UP);
            int targetSessions = (int) workouts.stream()
                .filter(workout -> workout.workoutType() != WorkoutType.REST_DAY)
                .count();
            weeks.add(new GeneratedPlan.GeneratedWeek(
                weekNumber,
                weekStart,
                weekEnd,
                phase,
                targetDistance,
                targetSessions,
                workouts
            ));
        }

        BigDecimal weeklyMileageTarget = weeks.stream()
            .map(GeneratedPlan.GeneratedWeek::targetDistanceKm)
            .max(Comparator.naturalOrder())
            .orElse(BigDecimal.ZERO)
            .setScale(1, RoundingMode.HALF_UP);

        return new GeneratedPlan(
            objectiveType,
            startDate,
            startDate.plusWeeks(weeks.size()).minusDays(1),
            weeks.size(),
            weeklyMileageTarget,
            weeks
        );
    }

    private List<GeneratedPlan.GeneratedWorkout> workouts(JsonNode workoutsNode,
                                                          LocalDate weekStart,
                                                          LocalDate weekEnd,
                                                          int weekNumber) {
        if (workoutsNode == null || !workoutsNode.isArray() || workoutsNode.size() != 7) {
            throw invalid("Week " + weekNumber + " must contain exactly 7 workouts.");
        }
        Map<LocalDate, JsonNode> byDate = new HashMap<>();
        for (JsonNode workoutNode : workoutsNode) {
            LocalDate date = dateValue(workoutNode, "scheduledDate");
            if (date.isBefore(weekStart) || date.isAfter(weekEnd)) {
                throw invalid("Workout date " + date + " is outside week " + weekNumber + ".");
            }
            if (byDate.put(date, workoutNode) != null) {
                throw invalid("Week " + weekNumber + " contains duplicate date " + date + ".");
            }
        }

        List<GeneratedPlan.GeneratedWorkout> workouts = new ArrayList<>();
        for (int day = 0; day < 7; day++) {
            LocalDate date = weekStart.plusDays(day);
            JsonNode workoutNode = byDate.get(date);
            if (workoutNode == null) {
                throw invalid("Week " + weekNumber + " is missing " + date + ".");
            }
            WorkoutType workoutType = enumValue(WorkoutType.class, workoutNode, "workoutType");
            WorkoutIntensity intensity = enumValue(WorkoutIntensity.class, workoutNode, "intensity");
            BigDecimal distance = decimalValue(workoutNode, "plannedDistanceKm");
            Integer duration = integerValue(workoutNode, "estimatedDurationSeconds");
            Integer paceMin = integerValue(workoutNode, "targetPaceMinSecPerKm");
            Integer paceMax = integerValue(workoutNode, "targetPaceMaxSecPerKm");
            String mainInstructions = textValue(workoutNode, "mainInstructions");

            if (workoutType == WorkoutType.REST_DAY) {
                if (intensity != WorkoutIntensity.REST) {
                    throw invalid("REST_DAY on " + date + " must use intensity REST.");
                }
                distance = null;
                duration = null;
                paceMin = null;
                paceMax = null;
            } else if (workoutType != WorkoutType.CROSS_TRAINING) {
                if (distance == null || distance.signum() <= 0) {
                    throw invalid("Workout " + date + " needs a positive plannedDistanceKm.");
                }
                if (duration == null || duration <= 0) {
                    throw invalid("Workout " + date + " needs a positive estimatedDurationSeconds.");
                }
                if (paceMin == null || paceMax == null || paceMin <= 0 || paceMax < paceMin) {
                    throw invalid("Workout " + date + " needs a valid target pace range.");
                }
            }

            if (workoutType != WorkoutType.REST_DAY && mainInstructions.isBlank()) {
                throw invalid("Workout " + date + " needs mainInstructions.");
            }

            workouts.add(new GeneratedPlan.GeneratedWorkout(
                date,
                workoutType,
                distance,
                duration,
                paceMin,
                paceMax,
                intensity,
                textValue(workoutNode, "warmupInstructions"),
                mainInstructions,
                textValue(workoutNode, "recoveryIntervals"),
                textValue(workoutNode, "cooldownInstructions"),
                textValue(workoutNode, "purpose"),
                textValue(workoutNode, "coachingExplanation")
            ));
        }
        return workouts;
    }

    private ObjectiveType objectiveType(JsonNode root, RunnerPlanInput input) {
        ObjectiveType objectiveType = enumValue(ObjectiveType.class, root, "objectiveType");
        if (!input.objectives().contains(objectiveType)) {
            throw invalid("The plan objective is not one of the runner's selected objectives.");
        }
        return objectiveType;
    }

    private JsonNode readObject(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            if (root == null || !root.isObject()) {
                throw invalid("The plan must be a JSON object.");
            }
            return root;
        } catch (JsonProcessingException exception) {
            throw new CoachUnavailableException(
                "Groq returned malformed training-plan JSON. Try generating the plan again.",
                exception);
        }
    }

    private String extractJson(String content) {
        String text = content == null ? "" : content.trim();
        if (text.startsWith("```")) {
            int newline = text.indexOf('\n');
            if (newline >= 0) {
                text = text.substring(newline + 1).trim();
            }
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw invalid("Groq did not return a JSON object.");
        }
        return text.substring(start, end + 1);
    }

    private <E extends Enum<E>> E enumValue(Class<E> type, JsonNode node, String field) {
        String value = requiredText(node, field).trim().toUpperCase(Locale.ROOT)
            .replace('-', '_').replace(' ', '_');
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException exception) {
            throw invalid("Unsupported " + field + " value: " + value + ".");
        }
    }

    private LocalDate dateValue(JsonNode node, String field) {
        String value = requiredText(node, field);
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw invalid("Invalid ISO date for " + field + ": " + value + ".");
        }
    }

    private BigDecimal decimalValue(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw invalid(field + " must be a number.");
        }
        return value.decimalValue().setScale(2, RoundingMode.HALF_UP);
    }

    private Integer integerValue(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw invalid(field + " must be a number.");
        }
        return value.asInt();
    }

    private String textValue(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText("").trim();
    }

    private String requiredText(JsonNode node, String field) {
        String value = textValue(node, field);
        if (value.isBlank()) {
            throw invalid("Missing " + field + ".");
        }
        return value;
    }

    private CoachUnavailableException invalid(String message) {
        return new CoachUnavailableException("Groq returned an invalid training plan: " + message);
    }
}
