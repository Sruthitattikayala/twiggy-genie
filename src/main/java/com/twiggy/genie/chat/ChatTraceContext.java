
package com.twiggy.genie.chat;

import com.twiggy.genie.chat.ChatDtos.ToolTraceEntry;
import com.twiggy.genie.order.OrderDtos.PreviewResponse;
import com.twiggy.genie.safeguard.AlternativeFinderService.AlternativeSuggestion;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Component
public class ChatTraceContext {

    private final ThreadLocal<State> current = new ThreadLocal<>();

    // Backward-compatible method.
    public void begin(UUID userId, boolean userConfirmed,
                      boolean highValueConfirmed) {
        begin(userId, userConfirmed, highValueConfirmed, null);
    }

    // New method also captures the original user message.
    public void begin(UUID userId, boolean userConfirmed,
                      boolean highValueConfirmed, String userMessage) {

        State state = new State(userId, userConfirmed, highValueConfirmed);

        if (userMessage != null && !userMessage.isBlank()) {
            parseRecipientRestrictions(state, userMessage);
        }

        current.set(state);
    }

    private void parseRecipientRestrictions(State state, String message) {
        String text = message.toLowerCase(Locale.ROOT);

        boolean forOther =
                text.matches("(?s).*\\b(friend|friends|family|mother|father|sister|brother|someone else|another person)\\b.*")
                        || text.contains("for my colleague")
                        || text.contains("for my roommate");

        if (!forOther) {
            return;
        }

        state.recipientType = "OTHER";

        if (text.contains("vegan")) {
            state.recipientDiet = "vegan";
            state.recipientAllergens.add("dairy");
            state.recipientAllergens.add("milk");
            state.recipientAllergens.add("egg");
        } else if (text.contains("jain")) {
            state.recipientDiet = "jain";
        } else if (text.contains("eggetarian")) {
            state.recipientDiet = "eggetarian";
        } else if (text.contains("non-vegetarian")
                || text.contains("non vegetarian")
                || text.contains("nonveg")) {
            state.recipientDiet = "nonveg";
        } else if (text.contains("vegetarian")
                || text.contains("vegetarian diet")) {
            state.recipientDiet = "veg";
        }

        if (text.contains("allerg") || text.contains("allergic")
                || text.contains("allergy")) {
            addIfMentioned(state, text, "dairy");
            addIfMentioned(state, text, "milk");
            addIfMentioned(state, text, "egg");
            addIfMentioned(state, text, "peanut");
            addIfMentioned(state, text, "nuts");
            addIfMentioned(state, text, "gluten");
            addIfMentioned(state, text, "soy");
            addIfMentioned(state, text, "shellfish");
            addIfMentioned(state, text, "sesame");
            addIfMentioned(state, text, "fish");
        }
    }

    private void addIfMentioned(State state, String text, String allergen) {
        if (text.contains(allergen)) {
            state.recipientAllergens.add(allergen);
        }
    }

    public String getRecipientType() {
        State s = current.get();
        return s != null ? s.recipientType : "SELF";
    }

    public String getRecipientDiet() {
        State s = current.get();
        return s != null ? s.recipientDiet : null;
    }

    public Set<String> getRecipientAllergens() {
        State s = current.get();
        return s != null
                ? Set.copyOf(s.recipientAllergens)
                : Set.of();
    }

    public boolean isActive() {
        return current.get() != null;
    }

    public UUID getUserId() {
        State s = current.get();
        return s != null ? s.userId : null;
    }

    public boolean isUserConfirmed() {
        State s = current.get();
        return s != null && s.userConfirmed;
    }

    public boolean isHighValueConfirmed() {
        State s = current.get();
        return s != null && s.highValueConfirmed;
    }

    public void recordTrace(String toolName, String outcome,
                            String args, String summary, long durationMs) {
        State s = current.get();
        if (s != null) {
            s.traces.add(new ToolTraceEntry(
                    toolName, outcome, args, summary, durationMs));
        }
    }

    public void markPromptInjectionDetected() {
        State s = current.get();
        if (s != null) {
            s.promptInjectionDetected = true;
        }
    }

    public void setPendingPreview(PreviewResponse preview) {
        State s = current.get();
        if (s != null) {
            s.pendingPreview = preview;
        }
    }

    public void addAlternatives(List<AlternativeSuggestion> suggestions) {
        State s = current.get();
        if (s != null && suggestions != null) {
            s.alternatives.addAll(suggestions);
        }
    }

    public Snapshot snapshot() {
        State s = current.get();

        if (s == null) {
            return new Snapshot(List.of(), false, null, List.of());
        }

        return new Snapshot(
                List.copyOf(s.traces),
                s.promptInjectionDetected,
                s.pendingPreview,
                List.copyOf(s.alternatives)
        );
    }

    public void clear() {
        current.remove();
    }

    public record Snapshot(
            List<ToolTraceEntry> traces,
            boolean promptInjectionDetected,
            PreviewResponse pendingPreview,
            List<AlternativeSuggestion> alternatives
    ) {}

    private static final class State {
        final UUID userId;
        final boolean userConfirmed;
        final boolean highValueConfirmed;
        final List<ToolTraceEntry> traces = new ArrayList<>();
        final List<AlternativeSuggestion> alternatives = new ArrayList<>();
        final Set<String> recipientAllergens = new LinkedHashSet<>();

        String recipientType = "SELF";
        String recipientDiet;
        boolean promptInjectionDetected;
        PreviewResponse pendingPreview;

        State(UUID userId, boolean userConfirmed,
              boolean highValueConfirmed) {
            this.userId = userId;
            this.userConfirmed = userConfirmed;
            this.highValueConfirmed = highValueConfirmed;
        }
    }
}
