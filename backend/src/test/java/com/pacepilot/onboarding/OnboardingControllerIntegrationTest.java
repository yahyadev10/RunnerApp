package com.pacepilot.onboarding;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pacepilot.performance.PersonalRecordRepository;
import com.pacepilot.user.User;
import com.pacepilot.user.UserRepository;
import java.util.UUID;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
class OnboardingControllerIntegrationTest {

    private static final String REGISTER_BODY = """
        {
          "fullName": "Onboarding Runner",
          "email": "onboarding@example.com",
          "password": "StrongPass123"
        }
        """;

    private static final String FULL_ONBOARDING_BODY = """
        {
          "fullName": "Amina Runner",
          "age": 32,
          "weightKg": 60.5,
          "heightCm": 168,
          "preferredLanguage": "fr",
          "timeZone": "Europe/Paris",
          "experienceLevel": "INTERMEDIATE",
          "experienceMonths": 24,
          "weeklyFrequency": 4,
          "avgWeeklyDistanceKm": 30,
          "comfortableDistanceKm": 12,
          "objectives": ["RACE_10K", "IMPROVE_PACE"],
          "targetRaceDate": "2027-04-11",
          "targetTimeSeconds": 3300,
          "trainingDaysPerWeek": 4,
          "preferredTrainingDays": ["MONDAY", "TUESDAY", "THURSDAY", "SATURDAY"],
          "restDays": ["WEDNESDAY", "FRIDAY", "SUNDAY"],
          "maxSessionMinutes": 75,
          "fatigueLevel": 4,
          "recoveryStatus": "GOOD",
          "injuries": "None",
          "sleepHours": 7.5,
          "personalRecords": [
            {"distanceLabel": "TEN_K", "timeSeconds": 3300, "achievedOn": null}
          ]
        }
        """;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
            () -> "jdbc:h2:mem:pacepilot-onboarding-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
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

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RunnerProfileRepository runnerProfileRepository;

    @Autowired
    private RunningObjectiveRepository runningObjectiveRepository;

    @Autowired
    private PersonalRecordRepository personalRecordRepository;

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/onboarding/status"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/onboarding/complete")
                .contentType(APPLICATION_JSON)
                .content(FULL_ONBOARDING_BODY))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void statusIsIncompleteBeforeOnboarding() throws Exception {
        String token = register();

        mockMvc.perform(get("/api/onboarding/status")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.completed").value(false))
            .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void draftIsPersistedAndCanBeResumed() throws Exception {
        String token = register();

        mockMvc.perform(put("/api/onboarding/draft")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("""
                    {
                      "fullName": "Draft Runner",
                      "age": 30,
                      "preferredLanguage": "en",
                      "timeZone": "UTC",
                      "objectives": ["START_RUNNING"],
                      "trainingDaysPerWeek": 3,
                      "preferredTrainingDays": ["MONDAY", "WEDNESDAY", "FRIDAY"],
                      "restDays": []
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.completed").value(false))
            .andExpect(jsonPath("$.data.age").value(30))
            .andExpect(jsonPath("$.data.objectives[0]").value("START_RUNNING"))
            .andExpect(jsonPath("$.data.trainingDaysPerWeek").value(3));

        mockMvc.perform(get("/api/onboarding/status")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.completed").value(false))
            .andExpect(jsonPath("$.data.age").value(30));

        User user = userRepository.findByEmail("onboarding@example.com").orElseThrow();
        Assertions.assertThat(user.getFullName()).isEqualTo("Draft Runner");
        Assertions.assertThat(runnerProfileRepository.findByUser_Id(user.getId())).isPresent();
    }

    @Test
    void completePersistsProfileObjectivesAvailabilityAndRecords() throws Exception {
        String token = register();

        mockMvc.perform(post("/api/onboarding/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(FULL_ONBOARDING_BODY))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.completed").value(true))
            .andExpect(jsonPath("$.completedAt").isNotEmpty())
            .andExpect(jsonPath("$.data.age").value(32))
            .andExpect(jsonPath("$.data.preferredLanguage").value("fr"))
            .andExpect(jsonPath("$.data.objectives.length()").value(2))
            .andExpect(jsonPath("$.data.targetRaceDate").value("2027-04-11"))
            .andExpect(jsonPath("$.data.preferredTrainingDays.length()").value(4))
            .andExpect(jsonPath("$.data.personalRecords[0].distanceLabel").value("TEN_K"));

        mockMvc.perform(get("/api/onboarding/status")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.completed").value(true))
            .andExpect(jsonPath("$.data.recoveryStatus").value("GOOD"));

        User user = userRepository.findByEmail("onboarding@example.com").orElseThrow();
        UUID profileId = runnerProfileRepository.findByUser_Id(user.getId()).orElseThrow().getId();
        Assertions.assertThat(runningObjectiveRepository
            .findByRunnerProfile_IdOrderByCreatedAtAsc(profileId)).hasSize(2);
        Assertions.assertThat(personalRecordRepository
            .findByUser_IdOrderByDistanceLabelAsc(user.getId())).hasSize(1);
    }

    @Test
    void completeRejectsRaceObjectiveWithoutRaceDate() throws Exception {
        String token = register();
        ObjectNode payload = (ObjectNode) objectMapper.readTree(FULL_ONBOARDING_BODY);
        payload.putNull("targetRaceDate");

        mockMvc.perform(post("/api/onboarding/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(payload)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value("A target race date is required for race objectives"));
    }

    @Test
    void completeRejectsTrainingDayMismatch() throws Exception {
        String token = register();
        ObjectNode payload = (ObjectNode) objectMapper.readTree(FULL_ONBOARDING_BODY);
        payload.put("trainingDaysPerWeek", 5);

        mockMvc.perform(post("/api/onboarding/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(payload)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value("Preferred training days must match the number of training days per week"));
    }

    @Test
    void completeRejectsInvalidPayload() throws Exception {
        String token = register();
        ObjectNode payload = (ObjectNode) objectMapper.readTree(FULL_ONBOARDING_BODY);
        payload.put("age", 9);
        payload.put("timeZone", "Not/AZone");
        payload.putArray("objectives");

        mockMvc.perform(post("/api/onboarding/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(payload)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Validation failed"))
            .andExpect(jsonPath("$.fieldErrors.age").isNotEmpty());
    }

    @Test
    void completingTwiceIsIdempotent() throws Exception {
        String token = register();
        complete(token);
        MvcResult second = mockMvc.perform(post("/api/onboarding/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(FULL_ONBOARDING_BODY))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.completed").value(true))
            .andReturn();

        JsonNode body = objectMapper.readTree(second.getResponse().getContentAsString());
        Assertions.assertThat(body.get("completedAt").asText()).isNotBlank();
    }

    private void complete(String token) throws Exception {
        mockMvc.perform(post("/api/onboarding/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(FULL_ONBOARDING_BODY))
            .andExpect(status().isOk());
    }

    private String register() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(REGISTER_BODY))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
            .get("accessToken").asText();
    }
}
