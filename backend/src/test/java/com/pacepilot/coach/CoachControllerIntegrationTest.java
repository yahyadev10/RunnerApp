package com.pacepilot.coach;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacepilot.coach.llm.CoachLlmClient;
import com.pacepilot.coach.llm.LlmAssistantMessage;
import com.pacepilot.coach.llm.LlmToolCall;
import com.pacepilot.coach.llm.LlmToolDefinition;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "app.openai.api-key=test-key")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(CoachControllerIntegrationTest.FakeLlmConfiguration.class)
class CoachControllerIntegrationTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
            () -> "jdbc:h2:mem:pacepilot-coach-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
                + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        registry.add("app.openai.model", () -> "test-model");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FakeLlmClient fakeLlmClient;

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/coach/status"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/coach/chat")
                .contentType(APPLICATION_JSON)
                .content("{\"message\":\"How is my training going?\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void exposesConfiguredStatusWithoutLeakingTheKey() throws Exception {
        String token = register("coach-status@example.com");

        mockMvc.perform(get("/api/coach/status")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.configured").value(true))
            .andExpect(jsonPath("$.model").value("test-model"))
            .andExpect(jsonPath("$.apiKey").doesNotExist());
    }

    @Test
    void chatUsesToolsAndPersistsTheConversation() throws Exception {
        String token = register("coach-chat@example.com");

        MvcResult chat = mockMvc.perform(post("/api/coach/chat")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("""
                    {"message":"How is my training going?","language":"fr"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").value("Answer from the fake coach."))
            .andExpect(jsonPath("$.language").value("fr"))
            .andExpect(jsonPath("$.conversationId").isNotEmpty())
            .andReturn();

        JsonNode body = objectMapper.readTree(chat.getResponse().getContentAsString());
        String conversationId = body.get("conversationId").asText();
        assertThat(fakeLlmClient.lastToolContent).contains("\"completed\":false");

        mockMvc.perform(get("/api/coach/conversations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(conversationId))
            .andExpect(jsonPath("$[0].messages.length()").value(2))
            .andExpect(jsonPath("$[0].messages[0].role").value("USER"))
            .andExpect(jsonPath("$[0].messages[1].role").value("ASSISTANT"));

        mockMvc.perform(post("/api/coach/chat")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("""
                    {"message":"And this week?","conversationId":"%s"}
                    """.formatted(conversationId)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.conversationId").value(conversationId));

        mockMvc.perform(get("/api/coach/conversations/" + conversationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.messages.length()").value(4));
    }

    @Test
    void conversationIsOwnerScoped() throws Exception {
        String owner = register("coach-owner@example.com");
        MvcResult chat = mockMvc.perform(post("/api/coach/chat")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner)
                .contentType(APPLICATION_JSON)
                .content("{\"message\":\"Review my week\"}"))
            .andExpect(status().isOk())
            .andReturn();
        String conversationId = objectMapper.readTree(chat.getResponse().getContentAsString())
            .get("conversationId").asText();

        String other = register("coach-other@example.com");
        mockMvc.perform(get("/api/coach/conversations/" + conversationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/coach/conversations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + other))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsBlankMessages() throws Exception {
        String token = register("coach-invalid@example.com");
        mockMvc.perform(post("/api/coach/chat")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"message\":\"   \"}"))
            .andExpect(status().isBadRequest());
    }

    private String register(String email) throws Exception {
        String body = """
            {
              "fullName": "Coach Runner",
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

    @TestConfiguration
    static class FakeLlmConfiguration {

        @Bean
        @Primary
        FakeLlmClient fakeLlmClient() {
            return new FakeLlmClient();
        }
    }

    static class FakeLlmClient implements CoachLlmClient {

        private String lastToolContent;

        @Override
        public LlmAssistantMessage complete(List<Map<String, Object>> messages,
                                            List<LlmToolDefinition> tools) {
            Map<String, Object> last = messages.get(messages.size() - 1);
            if ("tool".equals(last.get("role"))) {
                lastToolContent = String.valueOf(last.get("content"));
                return new LlmAssistantMessage("Answer from the fake coach.", List.of());
            }
            return new LlmAssistantMessage(null, List.of(
                new LlmToolCall("call_1", "getRunnerProfile", "{}")));
        }
    }
}
