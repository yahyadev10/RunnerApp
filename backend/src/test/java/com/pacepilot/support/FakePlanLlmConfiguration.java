package com.pacepilot.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pacepilot.coach.llm.CoachLlmClient;
import com.pacepilot.coach.llm.LlmAssistantMessage;
import com.pacepilot.coach.llm.LlmToolDefinition;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class FakePlanLlmConfiguration {

    @Bean
    @Primary
    public CoachLlmClient fakePlanLlmClient(ObjectMapper objectMapper) {
        return new FakePlanLlmClient(objectMapper);
    }

    static final class FakePlanLlmClient implements CoachLlmClient {

        private final ObjectMapper objectMapper;

        FakePlanLlmClient(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        public LlmAssistantMessage complete(List<Map<String, Object>> messages,
                                            List<LlmToolDefinition> tools) {
            LocalDate start = LocalDate.now(ZoneOffset.UTC);
            ObjectNode root = objectMapper.createObjectNode();
            root.put("objectiveType", "RACE_10K");
            root.put("startDate", start.toString());
            root.put("totalWeeks", 2);

            ArrayNode weeks = objectMapper.createArrayNode();
            for (int weekIndex = 0; weekIndex < 2; weekIndex++) {
                weeks.add(week(start, weekIndex));
            }
            root.set("weeks", weeks);
            return new LlmAssistantMessage(root.toString(), List.of());
        }

        private ObjectNode week(LocalDate start, int weekIndex) {
            LocalDate weekStart = start.plusWeeks(weekIndex);
            ObjectNode week = objectMapper.createObjectNode();
            week.put("weekNumber", weekIndex + 1);
            week.put("phase", weekIndex == 0 ? "BASE_BUILDING" : "DEVELOPMENT");
            week.put("targetDistanceKm", 24.0);
            week.put("targetSessions", 3);

            ArrayNode workouts = objectMapper.createArrayNode();
            for (int day = 0; day < 7; day++) {
                if (day == 0) {
                    workouts.add(easyRun(weekStart));
                } else if (day == 2) {
                    workouts.add(tempoRun(weekStart));
                } else if (day == 3) {
                    workouts.add(longRun(weekStart));
                } else {
                    workouts.add(restDay(weekStart, day));
                }
            }
            week.set("workouts", workouts);
            return week;
        }

        private ObjectNode easyRun(LocalDate weekStart) {
            ObjectNode workout = objectMapper.createObjectNode();
            workout.put("scheduledDate", weekStart.toString());
            workout.put("workoutType", "EASY_RUN");
            workout.put("plannedDistanceKm", 6.0);
            workout.put("estimatedDurationSeconds", 2100);
            workout.put("targetPaceMinSecPerKm", 360);
            workout.put("targetPaceMaxSecPerKm", 390);
            workout.put("intensity", "EASY");
            workout.put("warmupInstructions", "10 min easy jog and dynamic drills.");
            workout.put("mainInstructions", "Run 6 km at a comfortable conversational effort.");
            workout.put("recoveryIntervals", "");
            workout.put("cooldownInstructions", "5 min easy jog and stretching.");
            workout.put("purpose", "Build aerobic endurance.");
            workout.put("coachingExplanation", "Easy volume supports recovery and consistency.");
            return workout;
        }

        private ObjectNode tempoRun(LocalDate weekStart) {
            ObjectNode workout = objectMapper.createObjectNode();
            workout.put("scheduledDate", weekStart.plusDays(2).toString());
            workout.put("workoutType", "TEMPO_RUN");
            workout.put("plannedDistanceKm", 8.0);
            workout.put("estimatedDurationSeconds", 2880);
            workout.put("targetPaceMinSecPerKm", 330);
            workout.put("targetPaceMaxSecPerKm", 345);
            workout.put("intensity", "MODERATE");
            workout.put("warmupInstructions", "10 min easy jog.");
            workout.put("mainInstructions", "Run 5 km at tempo effort with 2 km easy before and after.");
            workout.put("recoveryIntervals", "3 min easy jog between tempo blocks.");
            workout.put("cooldownInstructions", "5 min easy jog.");
            workout.put("purpose", "Improve threshold endurance.");
            workout.put("coachingExplanation", "Tempo work raises sustainable pace for the 10K.");
            return workout;
        }

        private ObjectNode longRun(LocalDate weekStart) {
            ObjectNode workout = objectMapper.createObjectNode();
            workout.put("scheduledDate", weekStart.plusDays(3).toString());
            workout.put("workoutType", "LONG_RUN");
            workout.put("plannedDistanceKm", 10.0);
            workout.put("estimatedDurationSeconds", 3600);
            workout.put("targetPaceMinSecPerKm", 360);
            workout.put("targetPaceMaxSecPerKm", 390);
            workout.put("intensity", "EASY");
            workout.put("warmupInstructions", "10 min easy jog.");
            workout.put("mainInstructions", "Run 10 km relaxed and keep the effort controlled.");
            workout.put("recoveryIntervals", "");
            workout.put("cooldownInstructions", "5 min easy jog.");
            workout.put("purpose", "Develop long-run endurance.");
            workout.put("coachingExplanation", "The long run builds the aerobic base for the 10K.");
            return workout;
        }

        private ObjectNode restDay(LocalDate weekStart, int day) {
            ObjectNode workout = objectMapper.createObjectNode();
            workout.put("scheduledDate", weekStart.plusDays(day).toString());
            workout.put("workoutType", "REST_DAY");
            workout.put("intensity", "REST");
            workout.put("mainInstructions", "Rest and recover.");
            return workout;
        }
    }
}
