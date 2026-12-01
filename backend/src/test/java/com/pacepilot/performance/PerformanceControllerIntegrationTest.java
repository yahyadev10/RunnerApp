package com.pacepilot.performance;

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
import java.util.LinkedHashMap;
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
class PerformanceControllerIntegrationTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
            () -> "jdbc:h2:mem:pacepilot-performance-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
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
    void requiresAuthenticationAndRejectsInvalidRange() throws Exception {
        mockMvc.perform(get("/api/performance/summary"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/performance/trends"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/performance/personal-records"))
            .andExpect(status().isUnauthorized());

        String token = register("performance-invalid@example.com");
        mockMvc.perform(get("/api/performance/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .param("range", "YEAR"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(
                "Unsupported range. Use one of 7D, 30D, 3M, 6M or ALL"));
    }

    @Test
    void emptySummaryDoesNotFabricateMetrics() throws Exception {
        String token = register("performance-empty@example.com");

        mockMvc.perform(get("/api/performance/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.range").value("30D"))
            .andExpect(jsonPath("$.runCount").value(0))
            .andExpect(jsonPath("$.totalDistanceKm").value(0))
            .andExpect(jsonPath("$.avgPaceSecPerKm").doesNotExist())
            .andExpect(jsonPath("$.longestRunKm").value(0))
            .andExpect(jsonPath("$.plannedSessions").value(0))
            .andExpect(jsonPath("$.personalRecords").isEmpty())
            .andExpect(jsonPath("$.insights.length()").value(1))
            .andExpect(jsonPath("$.insights[0].code").value("NO_ACTIVITY"));

        mockMvc.perform(get("/api/performance/trends")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .param("range", "7D"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.granularity").value("DAY"))
            .andExpect(jsonPath("$.points.length()").value(7))
            .andExpect(jsonPath("$.points[6].runCount").value(0));
    }

    @Test
    void summarizesRealWorkoutsComparisonsRecordsAndTrends() throws Exception {
        String token = register("performance-real@example.com");
        completeOnboarding(token);
        JsonNode plan = generatePlan(token);
        JsonNode planned = firstRunningWorkout(plan);

        String firstId = createWorkout(token,
            manualBody(UUID.randomUUID(), 5.0, 1500, Instant.now().minusSeconds(120)));
        saveFeedback(token, firstId, 7, 5, 6, false);

        MvcResult plannedResult = mockMvc.perform(post(
                    "/api/workouts/" + planned.get("id").asText() + "/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(manualBody(UUID.randomUUID(), 6.0, 2200,
                    Instant.now().minusSeconds(90)))))
            .andExpect(status().isCreated())
            .andReturn();
        String plannedCompletedId = objectMapper
            .readTree(plannedResult.getResponse().getContentAsString())
            .get("id").asText();
        saveFeedback(token, plannedCompletedId, 6, 4, 7, false);

        createWorkout(token, manualBody(UUID.randomUUID(), 10.0, 3300,
            Instant.now().minusSeconds(60L * 60 * 24 * 60)));

        mockMvc.perform(get("/api/performance/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .param("range", "30D"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.runCount").value(2))
            .andExpect(jsonPath("$.totalDistanceKm").value(11.0))
            .andExpect(jsonPath("$.totalDurationSeconds").value(3700))
            .andExpect(jsonPath("$.avgPaceSecPerKm").value(336))
            .andExpect(jsonPath("$.longestRunKm").value(6.0))
            .andExpect(jsonPath("$.avgRpe").value(7))
            .andExpect(jsonPath("$.painReports").value(0))
            .andExpect(jsonPath("$.recentComparisons.length()").value(1))
            .andExpect(jsonPath("$.recentComparisons[0].plannedWorkoutId")
                .value(planned.get("id").asText()))
            .andExpect(jsonPath("$.recentComparisons[0].actualDistanceKm").value(6.0))
            .andExpect(jsonPath("$.personalRecords.length()").value(2))
            .andExpect(jsonPath("$.personalRecords[0].distanceLabel").value("FIVE_K"))
            .andExpect(jsonPath("$.personalRecords[0].timeSeconds").value(1500))
            .andExpect(jsonPath("$.insights[0].code").value("PERSONAL_RECORD"));

        mockMvc.perform(get("/api/performance/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .param("range", "3M"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.runCount").value(3))
            .andExpect(jsonPath("$.totalDistanceKm").value(21.0))
            .andExpect(jsonPath("$.avgPaceSecPerKm").value(333))
            .andExpect(jsonPath("$.personalRecords.length()").value(2))
            .andExpect(jsonPath("$.personalRecords[1].distanceLabel").value("TEN_K"));

        mockMvc.perform(get("/api/performance/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .param("range", "ALL"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.range").value("ALL"))
            .andExpect(jsonPath("$.runCount").value(3))
            .andExpect(jsonPath("$.previousPeriod.runCount").value(0));

        mockMvc.perform(get("/api/performance/trends")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .param("range", "7D"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.granularity").value("DAY"))
            .andExpect(jsonPath("$.points.length()").value(7))
            .andExpect(jsonPath("$.points[6].runCount").value(2))
            .andExpect(jsonPath("$.points[6].distanceKm").value(11.0));

        mockMvc.perform(get("/api/performance/trends")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .param("range", "30D"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.granularity").value("WEEK"));

        mockMvc.perform(get("/api/performance/personal-records")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].distanceLabel").value("FIVE_K"))
            .andExpect(jsonPath("$[1].distanceLabel").value("TEN_K"));
    }

    @Test
    void performanceIsOwnerScoped() throws Exception {
        String owner = register("performance-owner@example.com");
        createWorkout(owner, manualBody(UUID.randomUUID(), 5.0, 1500,
            Instant.now().minusSeconds(120)));

        String other = register("performance-other@example.com");
        mockMvc.perform(get("/api/performance/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other)
                .param("range", "ALL"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.runCount").value(0))
            .andExpect(jsonPath("$.totalDistanceKm").value(0))
            .andExpect(jsonPath("$.personalRecords").isEmpty());
    }

    private String createWorkout(String token, Map<String, Object> body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/workouts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(body)))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
            .get("id").asText();
    }

    private void saveFeedback(String token, String workoutId, int rpe, int tiredness,
                              int recovery, boolean pain) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("rpe", rpe);
        body.put("tiredness", tiredness);
        body.put("recovery", recovery);
        body.put("pain", pain);
        body.put("painDetails", pain ? "Tight calf" : null);
        body.put("comments", "Performance test");
        mockMvc.perform(post("/api/workouts/" + workoutId + "/feedback")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(json(body)))
            .andExpect(status().isOk());
    }

    private Map<String, Object> manualBody(UUID clientId, double distanceKm,
                                           int durationSeconds, Instant finishedAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clientWorkoutId", clientId.toString());
        body.put("startedAt", finishedAt.minusSeconds(durationSeconds).toString());
        body.put("finishedAt", finishedAt.toString());
        body.put("distanceKm", distanceKm);
        body.put("durationSeconds", durationSeconds);
        body.put("source", "MANUAL");
        return body;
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
              "fullName": "Performance Runner",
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
            .andExpect(status().isOk());
    }

    private String register(String email) throws Exception {
        String body = """
            {
              "fullName": "Performance Runner",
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
