package com.pacepilot.auth;

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacepilot.user.User;
import com.pacepilot.user.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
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
class AuthControllerIntegrationTest {

    private static final String REGISTER_BODY = """
        {
          "fullName": "Test Runner",
          "email": "runner@example.com",
          "password": "StrongPass123"
        }
        """;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
            () -> "jdbc:h2:mem:pacepilot-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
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
    private PasswordEncoder passwordEncoder;

    @Test
    void registerCreatesAccountAndReturnsTokens() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(REGISTER_BODY))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.accessToken", notNullValue()))
            .andExpect(jsonPath("$.refreshToken", notNullValue()))
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.user.email").value("runner@example.com"))
            .andExpect(jsonPath("$.user.role").value("USER"));

        Optional<User> stored = userRepository.findByEmail("runner@example.com");
        org.assertj.core.api.Assertions.assertThat(stored).isPresent();
        org.assertj.core.api.Assertions.assertThat(stored.get().getPasswordHash())
            .isNotEqualTo("StrongPass123");
        org.assertj.core.api.Assertions.assertThat(
            passwordEncoder.matches("StrongPass123", stored.get().getPasswordHash())).isTrue();
    }

    @Test
    void registerRejectsDuplicateEmail() throws Exception {
        register();
        mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(REGISTER_BODY))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("An account with this email already exists"));
    }

    @Test
    void registerRejectsInvalidPayload() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content("""
                    {"fullName":"A","email":"not-an-email","password":"short"}
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Validation failed"))
            .andExpect(jsonPath("$.fieldErrors.email", notNullValue()))
            .andExpect(jsonPath("$.fieldErrors.password", notNullValue()));
    }

    @Test
    void loginReturnsTokensAndRejectsWrongPassword() throws Exception {
        register();

        mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content("""
                    {"email":"runner@example.com","password":"StrongPass123"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken", notNullValue()));

        mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content("""
                    {"email":"runner@example.com","password":"WrongPassword!"}
                    """))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void meRequiresAuthenticationAndReturnsCurrentUser() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized());

        JsonNode auth = register();
        mockMvc.perform(get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.get("accessToken").asText()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("runner@example.com"))
            .andExpect(jsonPath("$.fullName").value("Test Runner"));
    }

    @Test
    void refreshRotatesTokensAndRevokesPreviousToken() throws Exception {
        JsonNode auth = register();
        String firstRefreshToken = auth.get("refreshToken").asText();

        MvcResult rotatedResult = postRefresh(firstRefreshToken)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken", notNullValue()))
            .andReturn();
        JsonNode rotated = objectMapper.readTree(rotatedResult.getResponse().getContentAsString());

        org.assertj.core.api.Assertions.assertThat(rotated.get("refreshToken").asText())
            .isNotEqualTo(firstRefreshToken);

        postRefresh(firstRefreshToken).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshToken() throws Exception {
        JsonNode auth = register();

        mockMvc.perform(post("/api/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + auth.get("accessToken").asText())
                .contentType(APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + auth.get("refreshToken").asText() + "\"}"))
            .andExpect(status().isNoContent());

        postRefresh(auth.get("refreshToken").asText()).andExpect(status().isUnauthorized());
    }

    private JsonNode register() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(REGISTER_BODY))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private org.springframework.test.web.servlet.ResultActions postRefresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
            .contentType(APPLICATION_JSON)
            .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
    }
}
