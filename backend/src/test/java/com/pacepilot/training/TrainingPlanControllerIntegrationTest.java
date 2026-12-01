package com.pacepilot.training;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacepilot.support.FakePlanLlmConfiguration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.assertj.core.api.Assertions;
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
class TrainingPlanControllerIntegrationTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
            () -> "jdbc:h2:mem:pacepilot-training-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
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
        mockMvc.perform(post("/api/training-plans/generate"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/training-plans/current"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/workouts/upcoming"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void generateBeforeOnboardingReturnsConflict() throws Exception {
        String token = register("training-pending@example.com");

        mockMvc.perform(post("/api/training-plans/generate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message")
                .value("Complete onboarding before generating a training plan"));
    }

    @Test
    void currentReturnsNotFoundWithoutPlan() throws Exception {
        String token = register("training-empty@example.com");
        completeOnboarding(token);

        mockMvc.perform(get("/api/training-plans/current")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isNotFound());
    }

    @Test
    void generatesAndFetchesPlanWeeksAndWorkouts() throws Exception {
        String token = register("training-runner@example.com");
        completeOnboarding(token);

        MvcResult generated = mockMvc.perform(post("/api/training-plans/generate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNotEmpty())
            .andExpect(jsonPath("$.objectiveType").value("RACE_10K"))
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.startDate").isNotEmpty())
            .andExpect(jsonPath("$.endDate").isNotEmpty())
            .andExpect(jsonPath("$.weeks.length()").isNotEmpty())
            .andExpect(jsonPath("$.weeks[0].workouts.length()").value(7))
            .andExpect(jsonPath("$.weeks[0].targetSessions").isNumber())
            .andReturn();

        JsonNode plan = objectMapper.readTree(generated.getResponse().getContentAsString());
        String planId = plan.get("id").asText();
        JsonNode workout = plan.get("weeks").get(0).get("workouts").get(0);
        String workoutId = workout.get("id").asText();

        mockMvc.perform(get("/api/training-plans/current")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(planId))
            .andExpect(jsonPath("$.weeks.length()")
                .value(plan.get("weeks").size()));

        mockMvc.perform(get("/api/training-plans/" + planId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(planId));

        mockMvc.perform(get("/api/training-plans/" + planId + "/weeks")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(plan.get("weeks").size()));

        mockMvc.perform(get("/api/workouts/upcoming")
                .param("days", "21")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray())
            .andExpect(jsonPath("$[0].planId").value(planId));

        mockMvc.perform(get("/api/workouts/" + workoutId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(workoutId))
            .andExpect(jsonPath("$.weekNumber").value(1))
            .andExpect(jsonPath("$.scheduledDate").value(workout.get("scheduledDate").asText()))
            .andExpect(jsonPath("$.purpose").isNotEmpty())
            .andExpect(jsonPath("$.coachingExplanation").isNotEmpty());
    }

    @Test
    void regenerationArchivesPreviousPlan() throws Exception {
        String token = register("training-regenerate@example.com");
        completeOnboarding(token);

        MvcResult firstResult = mockMvc.perform(post("/api/training-plans/generate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isCreated())
            .andReturn();
        String firstId = objectMapper.readTree(firstResult.getResponse().getContentAsString())
            .get("id").asText();

        MvcResult secondResult = mockMvc.perform(post("/api/training-plans/generate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isCreated())
            .andReturn();
        String secondId = objectMapper.readTree(secondResult.getResponse().getContentAsString())
            .get("id").asText();

        Assertions.assertThat(secondId).isNotEqualTo(firstId);

        mockMvc.perform(get("/api/training-plans/" + firstId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ARCHIVED"));

        mockMvc.perform(get("/api/training-plans/current")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(secondId));
    }

    @Test
    void plansAreScopedToTheirOwner() throws Exception {
        String owner = register("training-owner@example.com");
        completeOnboarding(owner);
        MvcResult generated = mockMvc.perform(post("/api/training-plans/generate")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner))
            .andExpect(status().isCreated())
            .andReturn();
        JsonNode plan = objectMapper.readTree(generated.getResponse().getContentAsString());
        String planId = plan.get("id").asText();
        String workoutId = plan.get("weeks").get(0).get("workouts").get(0).get("id").asText();

        String other = register("training-other@example.com");

        mockMvc.perform(get("/api/training-plans/" + planId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/workouts/" + workoutId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/workouts/upcoming")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    private void completeOnboarding(String token) throws Exception {
        LocalDate raceDate = LocalDate.now(ZoneOffset.UTC).plusWeeks(8);
        String body = """
            {
              "fullName": "Training Runner",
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
              "fullName": "Training Runner",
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
