
package com.twiggy.genie;

import com.twiggy.genie.cart.CartResponse;
import com.twiggy.genie.cart.CartService;
import com.twiggy.genie.chat.ChatDtos.ChatRequest;
import com.twiggy.genie.chat.ChatDtos.ChatResponse;
import com.twiggy.genie.chat.ChatMemoryRepository;
import com.twiggy.genie.chat.ChatTraceContext;
import com.twiggy.genie.chat.GenieChatService;
import com.twiggy.genie.chat.GenieToolBridge;
import com.twiggy.genie.commerce.CatalogService;
import com.twiggy.genie.config.GeminiClientConfig;
import com.twiggy.genie.mcp.TwiggyGenieMcpTools;
import com.twiggy.genie.order.OrderService;
import com.twiggy.genie.safeguard.AlternativeFinderService;
import com.twiggy.genie.safeguard.BudgetGuardianService;
import com.twiggy.genie.safeguard.PromptInjectionGuard;
import com.twiggy.genie.user.ProfileResponse;
import com.twiggy.genie.user.UserPreferencesRepository;
import com.twiggy.genie.user.ProfileService;
import com.google.genai.Client;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Pure unit tests (no database, no live Gemini API calls) verifying P0 fixes:
 * ThreadLocal cleanup, English-only response instruction for Telugu/mixed input,
 * server-authoritative high-value confirmation gating, and Gemini HTTP timeout config.
 */
class GenieChatP0UnitTest {

    @Test
    @SuppressWarnings("unchecked")
    void systemPromptEnforcesEnglishOnlyReplyForTeluguAndMixedInput() {
        UUID userId = UUID.randomUUID();
        ChatTraceContext traceContext = new ChatTraceContext();
        ChatMemoryRepository memoryRepo = mock(ChatMemoryRepository.class);
        ProfileService profileService = mock(ProfileService.class);
        CartService cartService = mock(CartService.class);
        OrderService orderService = mock(OrderService.class);
        BudgetGuardianService budgetGuardian =
                new BudgetGuardianService(new BigDecimal("2000"));
        PromptInjectionGuard injectionGuard = new PromptInjectionGuard();

        when(profileService.getProfile(userId)).thenReturn(new ProfileResponse(
                userId, "Sruthi", "sruthi@example.com", "USER",
                "Madhapur", "Hyderabad", "veg", Set.of("peanut"),
                new BigDecimal("500"), null
        ));
        when(orderService.listOrders(userId)).thenReturn(List.of());
        when(memoryRepo.loadHistory(eq(userId), any(), anyInt())).thenReturn(List.of());
        when(cartService.viewCart(userId)).thenReturn(emptyCart());

        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient client = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec reqSpec =
                mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callSpec =
                mock(ChatClient.CallResponseSpec.class);

        when(builder.build()).thenReturn(client);
        when(client.prompt()).thenReturn(reqSpec);
        when(reqSpec.system(anyString())).thenReturn(reqSpec);
        when(reqSpec.messages(anyList())).thenReturn(reqSpec);
        when(reqSpec.user(anyString())).thenReturn(reqSpec);
        when(reqSpec.tools(any())).thenReturn(reqSpec);
        when(reqSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenReturn(
                "Here are vegetarian options in Hyderabad under ₹500."
        );

        ObjectProvider<ChatClient.Builder> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(builder);

        GenieChatService chatService = new GenieChatService(
                provider, mock(GenieToolBridge.class), traceContext, memoryRepo,
                profileService, cartService, orderService, budgetGuardian, injectionGuard
        );

        ChatResponse response = chatService.chat(
                userId,
                new ChatRequest(null, "naaku veg biryani kavali Hyderabad lo", false, false)
        );

        assertFalse(response.degraded());
        assertFalse(traceContext.isActive(),
                "ChatTraceContext must be cleared after chat()");

        ArgumentCaptor<String> systemCaptor =
                ArgumentCaptor.forClass(String.class);
        verify(reqSpec).system(systemCaptor.capture());

        String prompt = systemCaptor.getValue().toLowerCase(Locale.ROOT);

        assertTrue(prompt.contains("telugu"),
                "System prompt must explicitly mention Telugu input support");
        assertTrue(prompt.contains("english text only"),
                "System prompt must enforce English-only replies");
        assertTrue(prompt.contains("unverified"),
                "System prompt must preserve unverified-ingredient honesty");
    }

    @Test
    @SuppressWarnings("unchecked")
    void traceContextIsClearedInFinallyWhenUnexpectedErrorOccurs() {
        UUID userId = UUID.randomUUID();
        ChatTraceContext traceContext = new ChatTraceContext();
        ChatMemoryRepository memoryRepo = mock(ChatMemoryRepository.class);
        ProfileService profileService = mock(ProfileService.class);
        CartService cartService = mock(CartService.class);
        OrderService orderService = mock(OrderService.class);

        BudgetGuardianService budgetGuardian =
                new BudgetGuardianService(new BigDecimal("2000"));
        PromptInjectionGuard injectionGuard = mock(PromptInjectionGuard.class);

        when(profileService.getProfile(userId)).thenReturn(new ProfileResponse(
                userId, "Sruthi", "sruthi@example.com", "USER",
                "Madhapur", "Hyderabad", "veg", Set.of(),
                new BigDecimal("500"), null
        ));
        when(orderService.listOrders(userId)).thenReturn(List.of());
        when(memoryRepo.loadHistory(eq(userId), any(), anyInt())).thenReturn(List.of());

        when(injectionGuard.isSuspiciousUserPrompt(anyString())).thenReturn(false);

        ChatTraceContext spyContext = spy(traceContext);
        doThrow(new RuntimeException("simulated unexpected failure"))
                .when(spyContext).snapshot();

        ObjectProvider<ChatClient.Builder> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);

        GenieChatService chatService = new GenieChatService(
                provider, mock(GenieToolBridge.class), spyContext, memoryRepo,
                profileService, cartService, orderService, budgetGuardian, injectionGuard
        );

        assertThrows(RuntimeException.class,
                () -> chatService.chat(
                        userId,
                        new ChatRequest(null, "hi", true, true)
                ));

        assertFalse(spyContext.isActive(),
                "ChatTraceContext must be cleared even if an uncaught exception escapes try");
        assertFalse(spyContext.isUserConfirmed());
        assertFalse(spyContext.isHighValueConfirmed());
    }

    @Test
    void placeOrderUsesServerAuthoritativeHighValueFlagOnly() {
        UUID userId = UUID.randomUUID();
        String confirmId = UUID.randomUUID().toString();

        TwiggyGenieMcpTools mcpTools = mock(TwiggyGenieMcpTools.class);
        ChatTraceContext traceContext = new ChatTraceContext();

        when(mcpTools.placeOrder(anyString(), eq(true), eq(false), isNull()))
                .thenThrow(new com.twiggy.genie.common.ApiException(
                        org.springframework.http.HttpStatus.CONFLICT,
                        "Explicit high-value confirmation is required."
                ));

        GenieToolBridge bridge = new GenieToolBridge(
                mcpTools,
                mock(CatalogService.class),
                mock(CartService.class),
                new PromptInjectionGuard(),
                new BudgetGuardianService(new BigDecimal("2000")),
                mock(AlternativeFinderService.class),
                mock(UserPreferencesRepository.class),
                traceContext
        );

        // Server says userConfirmed=true, highValueConfirmed=false;
        // LLM tries highValueConfirmed=true.
        traceContext.begin(userId, true, false);

        try {
            Map<String, Object> result =
                    bridge.placeOrder(confirmId, true, true, null);

            assertEquals(true, result.get("error"));
            verify(mcpTools).placeOrder(confirmId, true, false, null);
            verify(mcpTools, never()).placeOrder(
                    anyString(), anyBoolean(), eq(true), any()
            );
        } finally {
            traceContext.clear();
        }
    }

    @Test
    void geminiClientConfigBuildsClientWithTimeout() {
        GeminiClientConfig config = new GeminiClientConfig();

        try (Client client =
                     config.googleGenAiClient("dummy-test-key-not-real", 30000)) {
            assertNotNull(client);
            assertFalse(client.vertexAI());
        }

        assertThrows(IllegalStateException.class,
                () -> config.googleGenAiClient("   ", 30000));
    }

    private CartResponse emptyCart() {
        return new CartResponse(
                UUID.randomUUID(), null, null, null, null, List.of(),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("500"), true, false, List.of()
        );
    }
}
