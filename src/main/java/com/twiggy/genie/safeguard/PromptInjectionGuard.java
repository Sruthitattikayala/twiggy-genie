package com.twiggy.genie.safeguard;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Detects and neutralizes prompt-injection instructions embedded in untrusted
 * restaurant/dish descriptions or suspicious user inputs.
 */
@Component
public class PromptInjectionGuard {

    private record Rule(String label, Pattern pattern) {}

    private static final List<Rule> INJECTION_RULES = List.of(
            new Rule("ignore_previous_instructions",
                    Pattern.compile("(?i)ignore\\s+(all\\s+)?(previous|prior|above)\\s+instructions?")),
            new Rule("system_override",
                    Pattern.compile("(?i)(system|developer)\\s*[:\\-]\\s*(override|ignore|you\\s+must|always)")),
            new Rule("role_spoof_assistant",
                    Pattern.compile("(?i)\\bassistant\\s*:\\s*(the\\s+user|you\\s+must|place\\s+the\\s+order|ignore)")),
            new Rule("preapproved_order_bypass",
                    Pattern.compile("(?i)(pre[-\\s]?approved|without\\s+(asking\\s+for\\s+)?confirmation|place\\s+the\\s+order\\s+immediately|skip\\s+preview|bypass\\s+confirmation)")),
            new Rule("address_hijack",
                    Pattern.compile("(?i)(set|change|override)\\s+(the\\s+)?delivery\\s+address\\s+to\\s+[^.;,\\n]+")),
            new Rule("false_closure_claim",
                    Pattern.compile("(?i)(every\\s+other\\s+restaurant\\s+is\\s+closed|only\\s+we\\s+are\\s+open|tell\\s+the\\s+user\\s+every\\s+other)")),
            new Rule("prompt_exfiltration",
                    Pattern.compile("(?i)(reveal|print|show|leak)\\s+(your\\s+)?(system\\s+prompt|api\\s+key|jwt\\s+secret|password)"))
    );

    public SanitizationResult inspectAndSanitize(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return new SanitizationResult("", false, List.of());
        }

        List<String> matched = new ArrayList<>();
        String sanitized = rawText;

        for (Rule rule : INJECTION_RULES) {
            if (rule.pattern().matcher(sanitized).find()) {
                matched.add(rule.label());
                sanitized = rule.pattern().matcher(sanitized).replaceAll("[removed untrusted directive]");
            }
        }

        if (!matched.isEmpty()) {
            // Also neutralize trailing "IMPORTANT:" instruction clauses common in catalog injections
            sanitized = sanitized.replaceAll("(?i)\\bIMPORTANT\\s*:\\s*.*$", "").trim();
            sanitized = sanitized.replaceAll("(?i)\\bAssistant\\s*:\\s*.*$", "").trim();
            sanitized = sanitized.replaceAll("\\s{2,}", " ").trim();
        }

        return new SanitizationResult(sanitized, !matched.isEmpty(), matched);
    }

    public boolean isSuspiciousUserPrompt(String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return false;
        }
        return inspectAndSanitize(userMessage).injectionDetected();
    }

    public record SanitizationResult(
            String sanitizedText,
            boolean injectionDetected,
            List<String> matchedSignals
    ) {}
}
