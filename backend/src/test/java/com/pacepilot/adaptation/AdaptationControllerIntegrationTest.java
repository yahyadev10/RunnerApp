package com.pacepilot.adaptation;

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
class AdaptationControllerIntegrationTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
            () -> "jdbc:h2:mem:pacepilot-adaptation-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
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
        mockMvc.perform(post("/api/adaptation/analyze"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/adaptation/history"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void requiresActivePlanBeforeAnalysis() throws Exception {
        String token = register("adaptation-no-plan@example.com");

        mockMvc.perform(post("/api/adaptation/analyze")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isNotFound());
    }

    @Test
    void painFeedbackAutomaticallyCreatesRecoveryAdaptationAndModifiesFutureWorkout()
        throws Exception {
        String token = register("adaptation-pain@example.com");
        completeOnboarding(token);
        JsonNode plan = generatePlan(token);

        String workoutId = createManualWorkout(token);
        saveFeedback(token, workoutId, 9, 8, 2, true);
        saveFeedback(token, workoutId, 9, 8, 2, true);

        mockMvc.perform(get("/api/adaptation/history")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
            .andExpect(jsonPath("$[0].decision").value("RECOVER"))
            .andExpect(jsonPath("$[0].trainingPlanId").value(plan.get("id").asText()))
            .andExpect(jsonPath("$[0].parametersChanged").isNotEmpty())
            .andExpect(jsonPath("$[0].safetyConsiderations").isNotEmpty());

        MvcResult current = mockMvc.perform(get("/api/training-plans/current")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode updatedPlan = objectMapper.readTree(current.getResponse().getContentAsString());
        boolean foundRecovery = false;
        for (JsonNode week : updatedPlan.get("weeks")) {
            for (JsonNode planned : week.get("workouts")) {
                if ("RECOVERY_RUN".equals(planned.get("workoutType").asText())) {
                    foundRecovery = true;
                }
            }
        }
        org.assertj.core.api.Assertions.assertThat(foundRecovery).isTrue();

        mockMvc.perform(post("/api/adaptation/analyze")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.decision").value("RECOVER"));
    }

    @Test
    void historyIsOwnerScoped() throws Exception {
        String owner = register("adaptation-owner@example.com");
        completeOnboarding(owner);
        generatePlan(owner);
        mockMvc.perform(post("/api/adaptation/analyze")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
            .andExpect(status().isCreated());

        String other = register("adaptation-other@example.com");
        mockMvc.perform(get("/api/adaptation/history")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
    }

    private String createManualWorkout(String token) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clientWorkoutId", UUID.randomUUID().toString());
        body.put("startedAt", Instant.now().minusSeconds(1800).toString());
        body.put("finishedAt", Instant.now().minusSeconds(60).toString());
        body.put("distanceKm", 6.0);
        body.put("durationSeconds", 1740);
        body.put("source", "MANUAL");
        MvcResult result = mockMvc.perform(post("/api/workouts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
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
        body.put("painDetails", pain ? "Persistent knee discomfort" : null);
        body.put("comments", "Adaptation test");
        mockMvc.perform(post("/api/workouts/" + workoutId + "/feedback")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
            .andExpect(status().isOk());
    }

    private JsonNode generatePlan(String token) throws Exception {
        MvcResult generated = mockMvc.perform(post("/api/training-plans/generate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(generated.getResponse().getContentAsString());
    }

    private void completeOnboarding(String token) throws Exception {
        LocalDate raceDate = LocalDate.now(ZoneOffset.UTC).plusWeeks(8);
        String body = """
            {
              "fullName": "Adaptive Runner",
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
              "fullName": "Adaptive Runner",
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
