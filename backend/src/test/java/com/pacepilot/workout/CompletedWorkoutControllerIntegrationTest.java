package com.pacepilot.workout;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacepilot.support.FakePlanLlmConfiguration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(FakePlanLlmConfiguration.class)
class CompletedWorkoutControllerIntegrationTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
            () -> "jdbc:h2:mem:pacepilot-workout-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
                + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/workouts/completed"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/workouts")
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void manualWorkoutIsIdempotentAndComputesPace() throws Exception {
        String token = register("workout-manual@example.com");
        UUID clientId = UUID.randomUUID();

        MvcResult first = mockMvc.perform(post("/api/workouts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(manualBody(clientId, 5.0, 1500))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNotEmpty())
            .andExpect(jsonPath("$.clientWorkoutId").value(clientId.toString()))
            .andExpect(jsonPath("$.source").value("MANUAL"))
            .andExpect(jsonPath("$.avgPaceSecPerKm").value(300))
            .andExpect(jsonPath("$.gpsPointCount").value(0))
            .andReturn();
        String workoutId = objectMapper.readTree(first.getResponse().getContentAsString())
            .get("id").asText();

        mockMvc.perform(post("/api/workouts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(manualBody(clientId, 5.0, 1500))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(workoutId));

        mockMvc.perform(get("/api/workouts/completed")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(workoutId))
            .andExpect(jsonPath("$[0].gpsPoints.length()").value(0));

        mockMvc.perform(get("/api/workouts/completed/" + workoutId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.distanceKm").value(5.0))
            .andExpect(jsonPath("$.durationSeconds").value(1500));
    }

    @Test
    void completingPlannedWorkoutUpdatesPlanAndRejectsDuplicate() throws Exception {
        String token = register("workout-planned@example.com");
        completeOnboarding(token);
        JsonNode plan = generatePlan(token);
        JsonNode planned = firstRunningWorkout(plan);
        String plannedId = planned.get("id").asText();

        mockMvc.perform(post("/api/workouts/" + plannedId + "/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(manualBody(UUID.randomUUID(), 5.0, 1500))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.plannedWorkoutId").value(plannedId));

        mockMvc.perform(get("/api/workouts/" + plannedId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(post("/api/workouts/" + plannedId + "/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(manualBody(UUID.randomUUID(), 5.0, 1500))))
            .andExpect(status().isConflict());
    }

    @Test
    void gpsWorkoutStoresPointsAndIsOwnerScoped() throws Exception {
        String owner = register("workout-gps-owner@example.com");
        UUID clientId = UUID.randomUUID();

        MvcResult created = mockMvc.perform(post("/api/workouts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner)
                .contentType(APPLICATION_JSON)
                .content(json(gpsBody(clientId))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.source").value("GPS"))
            .andExpect(jsonPath("$.gpsPointCount").value(3))
            .andExpect(jsonPath("$.gpsPoints.length()").value(3))
            .andExpect(jsonPath("$.gpsPoints[0].sequenceNumber").value(0))
            .andExpect(jsonPath("$.gpsPoints[2].sequenceNumber").value(2))
            .andReturn();
        String workoutId = objectMapper.readTree(created.getResponse().getContentAsString())
            .get("id").asText();

        String other = register("workout-gps-other@example.com");
        mockMvc.perform(get("/api/workouts/completed/" + workoutId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/workouts/completed")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void feedbackIsUpsertedAndVisibleOnWorkout() throws Exception {
        String token = register("workout-feedback@example.com");
        MvcResult created = mockMvc.perform(post("/api/workouts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(manualBody(UUID.randomUUID(), 8.0, 2700))))
            .andExpect(status().isCreated())
            .andReturn();
        String workoutId = objectMapper.readTree(created.getResponse().getContentAsString())
            .get("id").asText();

        String firstFeedback = """
            {
              "rpe": 7,
              "tiredness": 5,
              "recovery": 6,
              "pain": false,
              "comments": "Steady session"
            }
            """;
        mockMvc.perform(post("/api/workouts/" + workoutId + "/feedback")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(firstFeedback))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rpe").value(7))
            .andExpect(jsonPath("$.pain").value(false));

        String updatedFeedback = """
            {
              "rpe": 9,
              "tiredness": 7,
              "recovery": 4,
              "pain": true,
              "painDetails": "Tight left calf",
              "comments": "Harder than expected"
            }
            """;
        mockMvc.perform(post("/api/workouts/" + workoutId + "/feedback")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(updatedFeedback))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rpe").value(9))
            .andExpect(jsonPath("$.pain").value(true))
            .andExpect(jsonPath("$.painDetails").value("Tight left calf"));

        mockMvc.perform(get("/api/workouts/completed/" + workoutId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.feedback.rpe").value(9))
            .andExpect(jsonPath("$.feedback.comments").value("Harder than expected"));
    }

    @Test
    void rejectsInvalidPayloads() throws Exception {
        String token = register("workout-invalid@example.com");

        Map<String, Object> manualWithPoints = manualBody(UUID.randomUUID(), 5.0, 1500);
        manualWithPoints.put("gpsPoints", points());
        mockMvc.perform(post("/api/workouts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(manualWithPoints)))
            .andExpect(status().isBadRequest());

        Map<String, Object> gpsWithoutPoints = gpsBody(UUID.randomUUID());
        gpsWithoutPoints.put("gpsPoints", List.of());
        mockMvc.perform(post("/api/workouts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(gpsWithoutPoints)))
            .andExpect(status().isBadRequest());

        MvcResult created = mockMvc.perform(post("/api/workouts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(manualBody(UUID.randomUUID(), 5.0, 1500))))
            .andExpect(status().isCreated())
            .andReturn();
        String workoutId = objectMapper.readTree(created.getResponse().getContentAsString())
            .get("id").asText();

        mockMvc.perform(post("/api/workouts/" + workoutId + "/feedback")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"rpe\": 11}"))
            .andExpect(status().isBadRequest());
    }

    private Map<String, Object> manualBody(UUID clientId, double distanceKm, int durationSeconds) {
        Instant finished = Instant.now().minusSeconds(60);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clientWorkoutId", clientId.toString());
        body.put("startedAt", finished.minusSeconds(durationSeconds).toString());
        body.put("finishedAt", finished.toString());
        body.put("distanceKm", distanceKm);
        body.put("durationSeconds", durationSeconds);
        body.put("source", "MANUAL");
        return body;
    }

    private Map<String, Object> gpsBody(UUID clientId) {
        Map<String, Object> body = manualBody(clientId, 0.42, 140);
        body.put("source", "GPS");
        body.put("elevationGainM", 6.5);
        body.put("routePolyline", "encoded-route");
        body.put("gpsPoints", points());
        return body;
    }

    private List<Map<String, Object>> points() {
        List<Map<String, Object>> points = new ArrayList<>();
        Instant start = Instant.now().minusSeconds(140);
        for (int index = 0; index < 3; index++) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("latitude", 48.8566 + index * 0.0004);
            point.put("longitude", 2.3522 + index * 0.0004);
            point.put("elevationM", 35.0 + index);
            point.put("accuracyM", 6.0);
            point.put("recordedAt", start.plusSeconds(index * 60L).toString());
            points.add(point);
        }
        return points;
    }

    private JsonNode generatePlan(String token) throws Exception {
        MvcResult generated = mockMvc.perform(post("/api/training-plans/generate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(generated.getResponse().getContentAsString());
    }

    private JsonNode firstRunningWorkout(JsonNode plan) {
        for (JsonNode workout : plan.get("weeks").get(0).get("workouts")) {
            if (!"REST_DAY".equals(workout.get("workoutType").asText())) {
                return workout;
            }
        }
        throw new AssertionError("Generated week has no running workout");
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private void completeOnboarding(String token) throws Exception {
        LocalDate raceDate = LocalDate.now(ZoneOffset.UTC).plusWeeks(8);
        String body = """
            {
              "fullName": "Workout Runner",
              "age": 31,
              "weightKg": 68,
              "heightCm": 178,
              "preferredLanguage": "en",
              "timeZone": "UTC",
              "experienceLevel": "INTERMEDIATE",
              "experienceMonths": 24,
              "weeklyFrequency": 4,
              "avgWeeklyDistanceKm": 30,
              "comfortableDistanceKm": 12,
              "objectives": ["RACE_10K"],
              "targetRaceDate": "%s",
              "targetTimeSeconds": 3300,
              "trainingDaysPerWeek": 4,
              "preferredTrainingDays": ["MONDAY", "TUESDAY", "THURSDAY", "SATURDAY"],
              "restDays": ["WEDNESDAY", "FRIDAY", "SUNDAY"],
              "maxSessionMinutes": 70,
              "fatigueLevel": 3,
              "recoveryStatus": "GOOD",
              "injuries": "None",
              "sleepHours": 7.5,
              "personalRecords": [
                {"distanceLabel": "FIVE_K", "timeSeconds": 1500, "achievedOn": null}
              ]
            }
            """.formatted(raceDate);
        mockMvc.perform(post("/api/onboarding/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.completed").value(true));
    }

    private String register(String email) throws Exception {
        String body = """
            {
              "fullName": "Workout Runner",
              "email": "%s",
              "password": "StrongPass123"
            }
            """.formatted(email);
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
            .get("accessToken").asText();
    }
}
