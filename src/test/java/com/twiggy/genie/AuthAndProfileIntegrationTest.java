package com.twiggy.genie;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration tests for Phase 2:
 * registration, BCrypt hashing, duplicate check, login, JWT protection,
 * profile/address/diet/allergen/budget management, and POST /api/eval/token.
 */
@SpringBootTest
class AuthAndProfileIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private JsonMapper jsonMapper;
    private final List<UUID> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        this.jsonMapper = JsonMapper.builder().build();
    }

    @AfterEach
    void cleanUp() {
        for (UUID userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        createdUserIds.clear();
    }

    @Test
    void registerLoginAndProfileFlowWorksEndToEnd() throws Exception {
        String email = "alice-" + UUID.randomUUID() + "@example.com";
        String rawPassword = "StrongPassword123!";

        // 1. Register succeeds with 201 Created and never returns password hash
        MvcResult registerResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alice Sharma",
                                  "email": "%s",
                                  "password": "%s",
                                  "confirmPassword": "%s"
                                }
                                """.formatted(email, rawPassword, rawPassword)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.email", is(email)))
                .andExpect(jsonPath("$.role", is("USER")))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        UUID userId = UUID.fromString(
                jsonMapper.readTree(registerResult.getResponse().getContentAsString()).get("id").asString()
        );
        createdUserIds.add(userId);

        // 2. Verify BCrypt hashing directly in PostgreSQL
        String storedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE id = ?", String.class, userId
        );
        assertNotEquals(rawPassword, storedHash);
        assertTrue(storedHash != null && storedHash.startsWith("$2"), "Password must be BCrypt-hashed");

        // 3. Duplicate email returns 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alice Clone",
                                  "email": "%s",
                                  "password": "%s",
                                  "confirmPassword": "%s"
                                }
                                """.formatted(email, rawPassword, rawPassword)))
                .andExpect(status().isConflict());

        // 4. Password mismatch returns 400 Bad Request
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Bob",
                                  "email": "bob-%s@example.com",
                                  "password": "Password123!",
                                  "confirmPassword": "DifferentPassword!"
                                }
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest());

        // 5. Wrong password login returns 401 Unauthorized
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "WrongPassword!"
                                }
                                """.formatted(email)))
                .andExpect(status().isUnauthorized());

        // 6. Valid login returns Bearer JWT
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, rawPassword)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", notNullValue()))
                .andExpect(jsonPath("$.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.user.email", is(email)))
                .andReturn();

        String jwt = jsonMapper.readTree(loginResult.getResponse().getContentAsString()).get("token").asString();

        // 7. Unauthenticated profile & MCP requests return 401
        mockMvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/mcp")).andExpect(status().isUnauthorized());

        // 8. Public restaurants & hello endpoints remain accessible
        mockMvc.perform(get("/api/hello")).andExpect(status().isOk());
        mockMvc.perform(get("/api/restaurants")).andExpect(status().isOk());

        // 9. GET /api/profile returns default veg preferences
        mockMvc.perform(get("/api/profile")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName", is("Alice Sharma")))
                .andExpect(jsonPath("$.diet", is("veg")));

        // 10. PUT /api/profile updates address, city, diet, allergens, and budget
        mockMvc.perform(put("/api/profile")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alice S.",
                                  "deliveryAddress": "12 MG Road, Indiranagar",
                                  "city": "Bengaluru",
                                  "diet": "jain",
                                  "allergens": ["Peanut", "DAIRY"],
                                  "defaultBudget": 750
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName", is("Alice S.")))
                .andExpect(jsonPath("$.deliveryAddress", is("12 MG Road, Indiranagar")))
                .andExpect(jsonPath("$.city", is("Bengaluru")))
                .andExpect(jsonPath("$.diet", is("jain")))
                .andExpect(jsonPath("$.allergens", containsInAnyOrder("dairy", "peanut")))
                .andExpect(jsonPath("$.defaultBudget", is(750)));

        // 11. Invalid diet is rejected with 400 Bad Request
        mockMvc.perform(put("/api/profile")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "diet": "keto"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void evalTokenSupportsAllFourCompetitionDietsAndIsolatesProfiles() throws Exception {
        for (String diet : List.of("veg", "jain", "eggetarian", "nonveg")) {
            MvcResult result = mockMvc.perform(post("/api/eval/token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "diet": "%s",
                                      "allergens": ["peanut", "dairy"],
                                      "city": "Hyderabad",
                                      "budget": 500
                                    }
                                    """.formatted(diet)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token", notNullValue()))
                    .andExpect(jsonPath("$.tokenType", is("Bearer")))
                    .andExpect(jsonPath("$.diet", is(diet)))
                    .andExpect(jsonPath("$.city", is("Hyderabad")))
                    .andExpect(jsonPath("$.budget", is(500)))
                    .andExpect(jsonPath("$.allergens", containsInAnyOrder("dairy", "peanut")))
                    .andReturn();

            JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsString());
            UUID evalUserId = UUID.fromString(body.get("userId").asString());
            createdUserIds.add(evalUserId);
            String token = body.get("token").asString();

            // Verify JWT authenticates directly against its isolated profile
            mockMvc.perform(get("/api/profile")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id", is(evalUserId.toString())))
                    .andExpect(jsonPath("$.role", is("EVAL")))
                    .andExpect(jsonPath("$.diet", is(diet)))
                    .andExpect(jsonPath("$.city", is("Hyderabad")))
                    .andExpect(jsonPath("$.allergens", containsInAnyOrder("dairy", "peanut")));
        }

        // Unsupported diet must return 400 Bad Request
        mockMvc.perform(post("/api/eval/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "diet": "vegan",
                                  "allergens": [],
                                  "city": "Hyderabad",
                                  "budget": 500
                                }
                                """))
                .andExpect(status().isBadRequest());
    }
}
