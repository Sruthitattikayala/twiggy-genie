package com.twiggy.genie.chat;

import com.twiggy.genie.cart.CartResponse;
import com.twiggy.genie.order.OrderDtos.PreviewResponse;
import com.twiggy.genie.safeguard.AlternativeFinderService.AlternativeSuggestion;
import com.twiggy.genie.safeguard.BudgetGuardianService.BudgetAssessment;

import java.util.List;
import java.util.UUID;

public final class ChatDtos {

    private ChatDtos() {}

    public record ChatRequest(
            UUID conversationId,
            String message,
            Boolean userConfirmed,
            Boolean highValueConfirmed
    ) {}

    public record ToolTraceEntry(
            String toolName,
            String outcome,
            String arguments,
            String summary,
            long durationMs
    ) {}

    public record ChatResponse(
            UUID conversationId,
            String reply,
            List<ToolTraceEntry> toolTrace,
            boolean promptInjectionDetected,
            CartResponse currentCart,
            BudgetAssessment budgetAssessment,
            PreviewResponse pendingPreview,
            List<AlternativeSuggestion> alternatives,
            boolean requiresConfirmation,
            boolean requiresHighValueConfirmation,
            boolean degraded
    ) {}

    public record ChatMessageView(
            UUID id,
            String role,
            String content,
            String createdAt
    ) {}

    public record ConversationSummary(
            UUID conversationId,
            String lastMessage,
            String updatedAt
    ) {}

    public record ToolLogView(
            UUID id,
            String toolName,
            String argumentsJson,
            String resultSummary,
            String outcome,
            Long durationMs,
            String createdAt
    ) {}
}
