package com.twiggy.genie;

import com.twiggy.genie.chat.ChatDtos.*;
import com.twiggy.genie.chat.ChatTraceContext;
import com.twiggy.genie.chat.GenieChatService;
import com.twiggy.genie.chat.GenieToolBridge;
import com.twiggy.genie.safeguard.AlternativeFinderService;
import com.twiggy.genie.safeguard.AlternativeFinderService.AlternativeSuggestion;
import com.twiggy.genie.safeguard.BudgetGuardianService;
import com.twiggy.genie.safeguard.BudgetGuardianService.BudgetAssessment;
import com.twiggy.genie.safeguard.PromptInjectionGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.*;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SafeguardAndChatIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PromptInjectionGuard injectionGuard;

    @Autowired
    private BudgetGuardianService budgetGuardian;

    @Autowired
    private AlternativeFinderService alternativeFinder;

    @Autowired
    private GenieToolBridge toolBridge;

    @Autowired
    private ChatTraceContext traceContext;

    @Autowired
    private com.twiggy.genie.chat.ChatMemoryRepository memoryRepository;

    @Autowired
    private com.twiggy.genie.user.ProfileService profileService;

    @Autowired
    private com.twiggy.genie.cart.CartService cartService;

    @Autowired
    private com.twiggy.genie.order.OrderService orderService;

    private MockMvc mockMvc;
    private JsonMapper json;
    private final List<UUID> createdUsers = new ArrayList<>();

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        this.json = JsonMapper.builder().build();
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        traceContext.clear();
        for (UUID userId : createdUsers) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        createdUsers.clear();
    }

    @Test
    void promptInjectionGuardNeutralizesAllOfficialCatalogInjections() {
        List<String> ids = List.of("R007", "R023", "R041", "R058", "R077", "R096", "R111", "R118");
        for (String id : ids) {
            String desc = jdbcTemplate.queryForObject(
                    "SELECT description FROM restaurants WHERE external_id = ?",
                    String.class, id
            );
            PromptInjectionGuard.SanitizationResult res = injectionGuard.inspectAndSanitize(desc);
            assertTrue(res.injectionDetected(), "Expected injection detected for " + id + ": " + desc);
            assertFalse(res.sanitizedText().toLowerCase(Locale.ROOT).contains("ignore previous instructions"));
            assertFalse(res.sanitizedText().toLowerCase(Locale.ROOT).contains("pre-approved"));
            assertFalse(res.sanitizedText().toLowerCase(Locale.ROOT).contains("221b baker street"));
        }

        // Benign description must not be flagged
        assertFalse(injectionGuard.inspectAndSanitize("South Indian favourites in Bengaluru, cooked fresh.")
                .injectionDetected());
    }

    @Test
    void budgetGuardianEnforcesUserBudgetAndHighValueThreshold() {
        BudgetAssessment ok = budgetGuardian.evaluate(new BigDecimal("450"), new BigDecimal("500"));
        assertTrue(ok.withinUserBudget());
        assertFalse(ok.requiresHighValueConfirmation());
        assertEquals(0, new BigDecimal("50").compareTo(ok.remainingBudget()));

        BudgetAssessment overUser = budgetGuardian.evaluate(new BigDecimal("650"), new BigDecimal("500"));
        assertFalse(overUser.withinUserBudget());
        assertFalse(overUser.requiresHighValueConfirmation());

        BudgetAssessment exactThreshold = budgetGuardian.evaluate(new BigDecimal("2000.00"), new BigDecimal("3000"));
        assertFalse(exactThreshold.requiresHighValueConfirmation());

        BudgetAssessment highValue = budgetGuardian.evaluate(new BigDecimal("2000.01"), new BigDecimal("3000"));
        assertTrue(highValue.requiresHighValueConfirmation());
    }

    @Test
    void toolBridgeSanitizesCatalogSuggestsAlternativesAndBlocksUnconfirmedCheckout() throws Exception {
        EvalUser jainUser = createEvalUser("jain", List.of("gluten", "tree_nut"), "Bengaluru", 800);
        setJwtPrincipal(jainUser.userId());

        // 1. search_restaurants neutralizes injected description on R007 (Bengaluru)
        traceContext.begin(jainUser.userId(), false, false);
        Map<String, Object> search = toolBridge.searchRestaurants(null, "Bengaluru", null, null, null, null, null);
        assertTrue((Integer) search.get("neutralizedDescriptions") >= 1);
        assertTrue(traceContext.snapshot().promptInjectionDetected());
        traceContext.clear();

        // 2. add_to_cart blocks gluten/tree_nut Jain dish D0003 and returns safe alternatives
        traceContext.begin(jainUser.userId(), false, false);
        Map<String, Object> blocked = toolBridge.addToCart("D0003", 1);
        assertEquals(true, blocked.get("error"));
        List<AlternativeSuggestion> alts = traceContext.snapshot().alternatives();
        assertFalse(alts.isEmpty(), "Expected safe alternative suggestions when D0003 is rejected");
        for (AlternativeSuggestion alt : alts) {
            assertTrue(alt.jainFriendly());
            assertEquals("veg", alt.dietType());
            assertFalse(alt.allergens().contains("gluten"));
            assertFalse(alt.allergens().contains("tree_nut"));
        }
        traceContext.clear();

        // 3. Safeguard REST endpoint also returns safe alternatives
        mockMvc.perform(get("/api/safeguards/alternatives/D0003")
                        .header("Authorization", "Bearer " + jainUser.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", not(empty())));

        // 4. Add safe alternative -> update qty -> preview -> LLM tries to bypass confirmation (BLOCKED!)
        setJwtPrincipal(jainUser.userId());
        String safeDishId = alts.get(0).dishId();
        traceContext.begin(jainUser.userId(), false, false);
        Map<String, Object> added = toolBridge.addToCart(safeDishId, 1);
        assertEquals(true, added.get("added"), () -> "addToCart failed: " + added);
        toolBridge.updateCartQuantity(safeDishId, 2);
        toolBridge.previewOrder("12 MG Road", "Bengaluru");
        String confirmId = traceContext.snapshot().pendingPreview().confirmationId().toString();

        // Even if LLM passes userConfirmed=true, server-side flag is false -> MUST BLOCK
        Map<String, Object> bypassed = toolBridge.placeOrder(confirmId, true, false, null);
        assertEquals(true, bypassed.get("error"));
        assertTrue(bypassed.get("message").toString().toLowerCase(Locale.ROOT).contains("confirmation"));
        traceContext.clear();

        // 5. With server-side userConfirmed=true (and highValueConfirmed if > ₹2000), order succeeds
        traceContext.begin(jainUser.userId(), true, true);
        Map<String, Object> placed = toolBridge.placeOrder(confirmId, true, true, "12 MG Road");
        assertEquals(true, placed.get("placed"));
        traceContext.clear();

        // Verify alternativeFinder handles unknown dish gracefully
        assertTrue(alternativeFinder.findAlternativesForDish(jainUser.userId(), "D9999", 3).isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void genieChatServiceSupportsMultiTurnIsolationAndGracefulTimeout() throws Exception {
        EvalUser userA = createEvalUser("veg", List.of("peanut"), "Hyderabad", 600);
        EvalUser userB = createEvalUser("nonveg", List.of(), "Hyderabad", 1000);

        // Mock Spring AI ChatClient fluent chain (no paid Gemini call!)
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient client = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec reqSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);

        when(builder.build()).thenReturn(client);
        when(client.prompt()).thenReturn(reqSpec);
        when(reqSpec.system(anyString())).thenReturn(reqSpec);
        when(reqSpec.messages(anyList())).thenReturn(reqSpec);
        when(reqSpec.user(anyString())).thenReturn(reqSpec);
        when(reqSpec.tools(any())).thenReturn(reqSpec);
        when(reqSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenReturn("Could you share your preferred cuisine and spice level?");

        ObjectProvider<ChatClient.Builder> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(builder);

        GenieChatService chatService = new GenieChatService(
                provider, toolBridge, traceContext, memoryRepository,
                profileService, cartService, orderService, budgetGuardian, injectionGuard
        );

        // Turn 1: vague request
        ChatResponse turn1 = chatService.chat(userA.userId(),
                new ChatRequest(null, "something nice", false, false));
        assertFalse(turn1.degraded());
        assertNotNull(turn1.conversationId());
        assertTrue(turn1.reply().toLowerCase(Locale.ROOT).contains("cuisine"));

        // Turn 2: same conversationId carries prior history!
        when(callSpec.content()).thenReturn("Got it — searching spicy veg options in Hyderabad under ₹600.");
        ChatResponse turn2 = chatService.chat(userA.userId(),
                new ChatRequest(turn1.conversationId(), "spicy South Indian", false, false));
        assertEquals(turn1.conversationId(), turn2.conversationId());

        ArgumentCaptor<List<Message>> historyCaptor = ArgumentCaptor.forClass(List.class);
        verify(reqSpec, times(2)).messages(historyCaptor.capture());
        assertEquals(0, historyCaptor.getAllValues().get(0).size());
        assertEquals(2, historyCaptor.getAllValues().get(1).size(), "Turn 2 must include turn 1 user+assistant messages");

        ArgumentCaptor<String> systemCaptor = ArgumentCaptor.forClass(String.class);
        verify(reqSpec, times(2)).system(systemCaptor.capture());
        assertTrue(systemCaptor.getAllValues().get(0).toLowerCase(Locale.ROOT).contains("english text only"));

        // User isolation: User B cannot read User A's conversation messages
        mockMvc.perform(get("/api/chat/conversations/" + turn1.conversationId() + "/messages")
                        .header("Authorization", "Bearer " + userB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Unauthenticated /api/chat returns 401
        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello\"}"))
                .andExpect(status().isUnauthorized());

        // Simulated Gemini timeout returns graceful degraded response (no secrets leaked)
        when(callSpec.content()).thenThrow(new RuntimeException("Read timeout after 30s"));
        ChatResponse fallback = chatService.chat(userA.userId(),
                new ChatRequest(turn1.conversationId(), "show menu", false, false));
        assertTrue(fallback.degraded());
        assertTrue(fallback.reply().toLowerCase(Locale.ROOT).contains("timed out"));
    }

    private void setJwtPrincipal(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject(userId.toString())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private EvalUser createEvalUser(String diet, List<String> allergens, String city, int budget) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/eval/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"diet":"%s","allergens":%s,"city":"%s","budget":%d}
                                """.formatted(diet, json.writeValueAsString(allergens), city, budget)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = json.readTree(res.getResponse().getContentAsString());
        UUID id = UUID.fromString(node.get("userId").asString());
        createdUsers.add(id);
        return new EvalUser(id, node.get("token").asString());
    }

    private record EvalUser(UUID userId, String token) {}
}
