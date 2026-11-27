package com.pacepilot.coach;

import com.pacepilot.adaptation.AdaptationService;
import com.pacepilot.adaptation.dto.AdaptationResponse;
import com.pacepilot.coach.llm.LlmToolDefinition;
import com.pacepilot.common.error.ResourceNotFoundException;
import com.pacepilot.performance.PerformanceRange;
import com.pacepilot.performance.PerformanceService;
import com.pacepilot.onboarding.OnboardingService;
import com.pacepilot.training.TrainingPlanService;
import com.pacepilot.training.dto.WorkoutResponse;
import com.pacepilot.user.User;
import com.pacepilot.workout.CompletedWorkoutService;
import com.pacepilot.workout.dto.CompletedWorkoutResponse;
import com.pacepilot.workout.dto.WorkoutFeedbackResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CoachToolService {

    private final OnboardingService onboardingService;
    private final TrainingPlanService trainingPlanService;
    private final CompletedWorkoutService completedWorkoutService;
    private final PerformanceService performanceService;
    private final AdaptationService adaptationService;

    public CoachToolService(OnboardingService onboardingService,
                            TrainingPlanService trainingPlanService,
                            CompletedWorkoutService completedWorkoutService,
                            PerformanceService performanceService,
                            AdaptationService adaptationService) {
        this.onboardingService = onboardingService;
        this.trainingPlanService = trainingPlanService;
        this.completedWorkoutService = completedWorkoutService;
        this.performanceService = performanceService;
        this.adaptationService = adaptationService;
    }

    public List<LlmToolDefinition> definitions() {
        return List.of(
            new LlmToolDefinition(
                "getRunnerProfile",
                "Return the runner's real onboarding profile, objectives, availability, constraints "
                    + "and personal records.",
                objectSchema(Map.of(), List.of())
            ),
            new LlmToolDefinition(
                "getCurrentTrainingPlan",
                "Return the active training plan with its weeks and planned workouts. Returns "
                    + "NO_ACTIVE_PLAN when the runner has not generated a plan.",
                objectSchema(Map.of(), List.of())
            ),
            new LlmToolDefinition(
                "getUpcomingWorkouts",
                "Return upcoming planned workouts for the next days, with distance, pace and "
                    + "instructions.",
                objectSchema(
                    Map.of("days", Map.of("type", "integer", "minimum", 1, "maximum", 90,
                        "description", "Number of days to look ahead, default 14")),
                    List.of()
                )
            ),
            new LlmToolDefinition(
                "getWorkoutHistory",
                "Return completed workouts with actual distance, duration, pace and feedback.",
                objectSchema(
                    Map.of("limit", Map.of("type", "integer", "minimum", 1, "maximum", 50,
                        "description", "Number of recent workouts, default 10")),
                    List.of()
                )
            ),
            new LlmToolDefinition(
                "getPerformanceTrends",
                "Return real summary and trend data for a period. Use 7D, 30D, 3M, 6M or ALL.",
                objectSchema(
                    Map.of("range", Map.of("type", "string",
                        "enum", List.of("7D", "30D", "3M", "6M", "ALL"),
                        "description", "Performance period, default 30D")),
                    List.of()
                )
            ),
            new LlmToolDefinition(
                "getRecoveryAssessment",
                "Return a deterministic recovery assessment from recent feedback. This is not a "
                    + "medical diagnosis.",
                objectSchema(Map.of(), List.of())
            ),
            new LlmToolDefinition(
                "analyzeCompletedWorkout",
                "Analyze one completed workout against its planned distance and target pace.",
                objectSchema(
                    Map.of("workoutId", Map.of("type", "string", "format", "uuid",
                        "description", "Completed workout identifier")),
                    List.of("workoutId")
                )
            ),
            new LlmToolDefinition(
                "requestTrainingPlanAdjustment",
                "Run the deterministic adaptation engine and apply any justified plan change. "
                    + "Only use when the runner explicitly asks to adapt, adjust or review the plan.",
                objectSchema(Map.of(), List.of())
            )
        );
    }

    public Object execute(User user, String toolName, Map<String, Object> arguments) {
        return switch (toolName) {
            case "getRunnerProfile" -> onboardingService.status(user);
            case "getCurrentTrainingPlan" -> currentPlan(user);
            case "getUpcomingWorkouts" -> upcoming(user, intArgument(arguments, "days", 14));
            case "getWorkoutHistory" -> completedWorkoutService.history(
                user, intArgument(arguments, "limit", 10));
            case "getPerformanceTrends" -> trends(user, stringArgument(arguments, "range", "30D"));
            case "getRecoveryAssessment" -> recovery(user);
            case "analyzeCompletedWorkout" -> analyzeWorkout(user, arguments);
            case "requestTrainingPlanAdjustment" -> adjustment(user);
            default -> Map.of("error", "Unknown tool: " + toolName);
        };
    }

    private Object currentPlan(User user) {
        try {
            return trainingPlanService.current(user);
        } catch (ResourceNotFoundException exception) {
            return Map.of("status", "NO_ACTIVE_PLAN",
                "message", "The runner has no active training plan.");
        }
    }

    private Object upcoming(User user, int days) {
        try {
            return trainingPlanService.upcoming(user, days);
        } catch (ResourceNotFoundException exception) {
            return Map.of("workouts", List.of(), "message", "No active training plan.");
        }
    }

    private Object trends(User user, String range) {
        PerformanceRange parsed = PerformanceRange.from(range);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", performanceService.summary(user, parsed));
        result.put("trends", performanceService.trends(user, parsed));
        result.put("personalRecords", performanceService.personalRecords(user));
        return result;
    }

    private Object recovery(User user) {
        List<CompletedWorkoutResponse> history = completedWorkoutService.history(user, 10);
        Instant cutoff = Instant.now().minus(Duration.ofDays(7));
        List<CompletedWorkoutResponse> recent = history.stream()
            .filter(workout -> workout.startedAt() != null
                && !workout.startedAt().isBefore(cutoff))
            .toList();
        List<WorkoutFeedbackResponse> feedback = recent.stream()
            .map(CompletedWorkoutResponse::feedback)
            .filter(value -> value != null)
            .toList();

        int painReports = (int) feedback.stream()
            .filter(value -> Boolean.TRUE.equals(value.pain()))
            .count();
        Integer avgRecovery = average(feedback.stream().map(WorkoutFeedbackResponse::recovery)
            .toList());
        Integer avgTiredness = average(feedback.stream().map(WorkoutFeedbackResponse::tiredness)
            .toList());
        Integer avgRpe = average(feedback.stream().map(WorkoutFeedbackResponse::rpe).toList());

        String status;
        if (feedback.isEmpty()) {
            status = "UNKNOWN";
        } else if (painReports > 0) {
            status = "RECOVER";
        } else if (avgRecovery != null && avgRecovery <= 3
            || avgRpe != null && avgRpe >= 8) {
            status = "CAUTION";
        } else if (avgRecovery != null && avgRecovery >= 7
            && avgRpe != null && avgRpe <= 6) {
            status = "READY";
        } else {
            status = "MODERATE";
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", status);
        result.put("feedbackCount", feedback.size());
        result.put("avgRecovery", avgRecovery);
        result.put("avgTiredness", avgTiredness);
        result.put("avgRpe", avgRpe);
        result.put("painReports", painReports);
        result.put("windowDays", 7);
        result.put("disclaimer", "This is a training-load signal, not a medical diagnosis.");
        return result;
    }

    private Object analyzeWorkout(User user, Map<String, Object> arguments) {
        String rawId = stringArgument(arguments, "workoutId", null);
        if (rawId == null) {
            return Map.of("error", "workoutId is required");
        }
        try {
            CompletedWorkoutResponse workout =
                completedWorkoutService.get(user, UUID.fromString(rawId));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("completedWorkoutId", workout.id());
            result.put("startedAt", workout.startedAt());
            result.put("distanceKm", workout.distanceKm());
            result.put("durationSeconds", workout.durationSeconds());
            result.put("avgPaceSecPerKm", workout.avgPaceSecPerKm());
            result.put("feedback", workout.feedback());
            if (workout.plannedWorkoutId() != null) {
                WorkoutResponse planned = trainingPlanService.workout(
                    user, workout.plannedWorkoutId());
                result.put("plannedWorkoutId", planned.id());
                result.put("plannedWorkoutType", planned.workoutType());
                result.put("plannedDistanceKm", planned.plannedDistanceKm());
                result.put("targetPaceMinSecPerKm", planned.targetPaceMinSecPerKm());
                result.put("targetPaceMaxSecPerKm", planned.targetPaceMaxSecPerKm());
                result.put("plannedInstructions", planned.mainInstructions());
            }
            return result;
        } catch (IllegalArgumentException exception) {
            return Map.of("error", "Invalid workoutId");
        } catch (ResourceNotFoundException exception) {
            return Map.of("error", "Completed workout not found");
        }
    }

    private Object adjustment(User user) {
        try {
            AdaptationResponse response = adaptationService.analyze(user);
            return response;
        } catch (ResourceNotFoundException exception) {
            return Map.of("status", "NO_ACTIVE_PLAN",
                "message", "No active plan is available to adapt.");
        }
    }

    private int intArgument(Map<String, Object> arguments, String name, int fallback) {
        Object value = arguments == null ? null : arguments.get(name);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private String stringArgument(Map<String, Object> arguments, String name, String fallback) {
        Object value = arguments == null ? null : arguments.get(name);
        return value instanceof String text && !text.isBlank() ? text : fallback;
    }

    private Integer average(List<Integer> values) {
        List<Integer> present = values.stream().filter(value -> value != null).toList();
        if (present.isEmpty()) {
            return null;
        }
        return (int) Math.round(present.stream().mapToInt(Integer::intValue).average().orElse(0));
    }

    private Map<String, Object> objectSchema(Map<String, Object> properties,
                                             List<String> required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("additionalProperties", false);
        if (!required.isEmpty()) {
            schema.put("required", new ArrayList<>(required));
        }
        return schema;
    }
}
