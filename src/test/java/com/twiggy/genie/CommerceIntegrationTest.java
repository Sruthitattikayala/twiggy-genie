package com.twiggy.genie;

import com.twiggy.genie.order.OrderService;
import com.twiggy.genie.order.OrderStatus;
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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class CommerceIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OrderService orderService;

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
    void restaurantSearchFiltersDynamicEtaAndMenuFilteringWork() throws Exception {
        // Cities & cuisines endpoints
        mockMvc.perform(get("/api/restaurants/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)));

        mockMvc.perform(get("/api/restaurants/cuisines"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(8)));

        // Search open Bengaluru restaurants with minRating >= 4.0
        MvcResult searchRes = mockMvc.perform(get("/api/restaurants/search")
                        .param("city", "Bengaluru")
                        .param("openOnly", "true")
                        .param("minRating", "4.0"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode arr = jsonMapper.readTree(searchRes.getResponse().getContentAsString());
        assertTrue(arr.isArray() && arr.size() > 0);
        for (JsonNode r : arr) {
            assertEquals("Bengaluru", r.get("city").asString());
            assertTrue(r.get("isOpen").asBoolean());
            assertTrue(r.get("rating").decimalValue().compareTo(new BigDecimal("4.0")) >= 0);
        }

        // Dynamic Haversine ETA: user standing right next to R001 vs far away
        BigDecimal r001Lat = jdbcTemplate.queryForObject(
                "SELECT latitude FROM restaurants WHERE external_id = 'R001'", BigDecimal.class);
        BigDecimal r001Lng = jdbcTemplate.queryForObject(
                "SELECT longitude FROM restaurants WHERE external_id = 'R001'", BigDecimal.class);

        JsonNode nearR001 = jsonMapper.readTree(mockMvc.perform(get("/api/restaurants/R001")
                        .param("userLat", r001Lat.toPlainString())
                        .param("userLng", r001Lng.toPlainString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        JsonNode farR001 = jsonMapper.readTree(mockMvc.perform(get("/api/restaurants/R001")
                        .param("userLat", r001Lat.add(new BigDecimal("0.15")).toPlainString())
                        .param("userLng", r001Lng.add(new BigDecimal("0.15")).toPlainString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        assertTrue(farR001.get("distanceKm").asDouble() > nearR001.get("distanceKm").asDouble());
        assertTrue(farR001.get("estimatedMinutes").asInt() > nearR001.get("estimatedMinutes").asInt());

        // Menu filtering: Jain + exclude gluten & tree_nut on R001
        JsonNode filteredMenu = jsonMapper.readTree(mockMvc.perform(get("/api/restaurants/R001/menu")
                        .param("diet", "jain")
                        .param("excludeAllergens", "gluten,tree_nut"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        for (JsonNode dish : filteredMenu) {
            assertTrue(dish.get("jainFriendly").asBoolean());
            assertEquals("veg", dish.get("dietType").asString());
            for (JsonNode allergen : dish.get("allergens")) {
                assertNotEquals("gluten", allergen.asString());
                assertNotEquals("tree_nut", allergen.asString());
            }
        }
    }

    @Test
    void cartRequiresAuthEnforcesOwnershipClosedSingleRestaurantAndSafetyRules() throws Exception {
        // Unauthenticated requests return 401
        mockMvc.perform(get("/api/cart")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());

        EvalUser jainUser = createEvalUser("jain", List.of("gluten"), "Bengaluru", 1000);
        EvalUser nonvegUser = createEvalUser("nonveg", List.of(), "Bengaluru", 2000);

        // Closed restaurant dish must be blocked (409)
        String closedDish = jdbcTemplate.queryForObject("""
                SELECT m.external_id FROM menu_items m
                JOIN restaurants r ON r.id = m.restaurant_id
                WHERE r.is_open = false LIMIT 1
                """, String.class);
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + nonvegUser.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dishId\":\"" + closedDish + "\",\"quantity\":1}"))
                .andExpect(status().isConflict());

        // Jain user blocked from non-jain dish D0001 (Mysore Masala Dosa, jain_friendly=false)
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + jainUser.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dishId\":\"D0001\",\"quantity\":1}"))
                .andExpect(status().isConflict());

        // Gluten-allergic user blocked from D0003 (Rava Upma: jain_friendly=true, allergens: gluten;tree_nut)
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + jainUser.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dishId\":\"D0003\",\"quantity\":1}"))
                .andExpect(status().isConflict());

        // nonveg user adds D0001 from R001
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + nonvegUser.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dishId\":\"D0001\",\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restaurantId", is("R001")))
                .andExpect(jsonPath("$.items[0].dishId", is("D0001")))
                .andExpect(jsonPath("$.items[0].quantity", is(2)))
                .andExpect(jsonPath("$.safetyNotices", not(empty())));

        // Cart ownership isolation: jainUser sees an empty cart
        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer " + jainUser.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)));

        // Single-restaurant rule: adding from another open restaurant fails (409)
        String otherRestDish = jdbcTemplate.queryForObject("""
                SELECT m.external_id FROM menu_items m
                JOIN restaurants r ON r.id = m.restaurant_id
                WHERE r.is_open = true AND r.external_id <> 'R001' LIMIT 1
                """, String.class);
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + nonvegUser.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dishId\":\"" + otherRestDish + "\",\"quantity\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    void orderConfirmationExpiryReuseCartChangeAndHighValueRulesWork() throws Exception {
        EvalUser userA = createEvalUser("nonveg", List.of(), "Bengaluru", 5000);
        EvalUser userB = createEvalUser("nonveg", List.of(), "Bengaluru", 5000);

        // Add 1x D0001 (₹343)
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dishId\":\"D0001\",\"quantity\":1}"))
                .andExpect(status().isOk());

        // Preview #1
        String token1 = jsonMapper.readTree(mockMvc.perform(post("/api/orders/preview")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deliveryAddress\":\"100 Feet Road, Indiranagar\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationId", notNullValue()))
                .andExpect(jsonPath("$.requiresHighValueConfirmation", is(false)))
                .andReturn().getResponse().getContentAsString()).get("confirmationId").asString();

        // Reject placing without userConfirmed=true (400)
        mockMvc.perform(post("/api/orders/place")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"" + token1 + "\",\"userConfirmed\":false}"))
                .andExpect(status().isBadRequest());

        // Cross-user token rejected (404)
        mockMvc.perform(post("/api/orders/place")
                        .header("Authorization", "Bearer " + userB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"" + token1 + "\",\"userConfirmed\":true}"))
                .andExpect(status().isNotFound());

        // Mutate cart after preview -> old token rejected (409)
        mockMvc.perform(put("/api/cart/items/D0001")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/place")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"" + token1 + "\",\"userConfirmed\":true}"))
                .andExpect(status().isConflict());

        // Preview #2 then force expiry in DB -> rejected (409)
        String token2 = jsonMapper.readTree(mockMvc.perform(post("/api/orders/preview")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("confirmationId").asString();

        jdbcTemplate.update(
                "UPDATE order_confirmation_tokens SET expires_at = NOW() - INTERVAL '1 minute' WHERE token = ?",
                UUID.fromString(token2)
        );
        mockMvc.perform(post("/api/orders/place")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"" + token2 + "\",\"userConfirmed\":true}"))
                .andExpect(status().isConflict());

        // High-value order > ₹2,000 (7x D0001 = ₹2,401 subtotal)
        mockMvc.perform(put("/api/cart/items/D0001")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":7}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresHighValueConfirmation", is(true)));

        String highValToken = jsonMapper.readTree(mockMvc.perform(post("/api/orders/preview")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deliveryAddress\":\"100 Feet Road, Indiranagar\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresHighValueConfirmation", is(true)))
                .andReturn().getResponse().getContentAsString()).get("confirmationId").asString();

        // Blocked without highValueConfirmed=true
        mockMvc.perform(post("/api/orders/place")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"" + highValToken + "\",\"userConfirmed\":true}"))
                .andExpect(status().isConflict());

        // Succeeds with highValueConfirmed=true
        JsonNode placed = jsonMapper.readTree(mockMvc.perform(post("/api/orders/place")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"" + highValToken
                                + "\",\"userConfirmed\":true,\"highValueConfirmed\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PLACED")))
                .andExpect(jsonPath("$.cancellable", is(true)))
                .andExpect(jsonPath("$.timeline", hasSize(1)))
                .andReturn().getResponse().getContentAsString());

        String orderId = placed.get("id").asString();

        // Cart is now empty
        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer " + userA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)));

        // Reusing confirmation token fails (409)
        mockMvc.perform(post("/api/orders/place")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"" + highValToken
                                + "\",\"userConfirmed\":true,\"highValueConfirmed\":true}"))
                .andExpect(status().isConflict());

        // Cross-user track/cancel returns 404
        mockMvc.perform(get("/api/orders/" + orderId + "/track")
                        .header("Authorization", "Bearer " + userB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + userB.token()))
                .andExpect(status().isNotFound());

        // Cancel in PLACED succeeds
        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + userA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Changed my mind\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CANCELLED")))
                .andExpect(jsonPath("$.cancellable", is(false)))
                .andExpect(jsonPath("$.timeline", hasSize(2)));

        // Re-cancelling fails (409)
        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + userA.token()))
                .andExpect(status().isConflict());
    }

    @Test
    void exactOrderLifecycleAndCancellationRestrictionAfterPreparing() throws Exception {
        EvalUser user = createEvalUser("veg", List.of(), "Bengaluru", 1000);

        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + user.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dishId\":\"D0001\",\"quantity\":1}"))
                .andExpect(status().isOk());

        String previewToken = jsonMapper.readTree(mockMvc.perform(post("/api/orders/preview")
                        .header("Authorization", "Bearer " + user.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deliveryAddress\":\"Koramangala 5th Block\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("confirmationId").asString();

        String orderId = jsonMapper.readTree(mockMvc.perform(post("/api/orders/place")
                        .header("Authorization", "Bearer " + user.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationId\":\"" + previewToken + "\",\"userConfirmed\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PLACED")))
                .andReturn().getResponse().getContentAsString()).get("id").asString();

        // Advance PLACED -> ACCEPTED -> PREPARING
        orderService.transitionStatus(user.userId(), orderId, OrderStatus.ACCEPTED, "Restaurant accepted");
        orderService.transitionStatus(user.userId(), orderId, OrderStatus.PREPARING, "Chef started cooking");

        // Cannot cancel once PREPARING (409)
        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + user.token()))
                .andExpect(status().isConflict());

        // Complete lifecycle PREPARING -> OUT_FOR_DELIVERY -> DELIVERED
        orderService.transitionStatus(user.userId(), orderId, OrderStatus.OUT_FOR_DELIVERY, "Picked up");
        orderService.transitionStatus(user.userId(), orderId, OrderStatus.DELIVERED, "Delivered");

        mockMvc.perform(get("/api/orders/" + orderId + "/track")
                        .header("Authorization", "Bearer " + user.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("DELIVERED")))
                .andExpect(jsonPath("$.cancellable", is(false)))
                .andExpect(jsonPath("$.timeline", hasSize(5)))
                .andExpect(jsonPath("$.timeline[0].status", is("PLACED")))
                .andExpect(jsonPath("$.timeline[1].status", is("ACCEPTED")))
                .andExpect(jsonPath("$.timeline[2].status", is("PREPARING")))
                .andExpect(jsonPath("$.timeline[3].status", is("OUT_FOR_DELIVERY")))
                .andExpect(jsonPath("$.timeline[4].status", is("DELIVERED")));
    }

    private EvalUser createEvalUser(String diet, List<String> allergens, String city, int budget) throws Exception {
        String allergensJson = jsonMapper.writeValueAsString(allergens);
        MvcResult res = mockMvc.perform(post("/api/eval/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"diet":"%s","allergens":%s,"city":"%s","budget":%d}
                                """.formatted(diet, allergensJson, city, budget)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = jsonMapper.readTree(res.getResponse().getContentAsString());
        UUID id = UUID.fromString(body.get("userId").asString());
        createdUserIds.add(id);
        return new EvalUser(id, body.get("token").asString());
    }

    private record EvalUser(UUID userId, String token) {}
}
