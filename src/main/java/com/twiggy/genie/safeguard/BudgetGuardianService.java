package com.twiggy.genie.safeguard;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Monitors cart/order totals against the user's saved default budget and the
 * mandatory high-value threshold (default ₹2,000) requiring extra confirmation.
 */
@Service
public class BudgetGuardianService {

    private final BigDecimal highValueThreshold;

    public BudgetGuardianService(
            @Value("${app.order.high-value-threshold:2000}") BigDecimal highValueThreshold
    ) {
        this.highValueThreshold = highValueThreshold;
    }

    public BudgetAssessment evaluate(BigDecimal totalAmount, BigDecimal userBudget) {
        BigDecimal safeTotal = totalAmount != null
                ? totalAmount.setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        boolean hasUserBudget = userBudget != null && userBudget.compareTo(BigDecimal.ZERO) > 0;
        BigDecimal remaining = hasUserBudget
                ? userBudget.subtract(safeTotal).setScale(2, RoundingMode.HALF_UP)
                : null;
        boolean withinUserBudget = !hasUserBudget || safeTotal.compareTo(userBudget) <= 0;
        boolean requiresHighValue = safeTotal.compareTo(highValueThreshold) > 0;

        String message;
        if (requiresHighValue && !withinUserBudget) {
            message = "High-value alert: total ₹" + safeTotal + " exceeds both your budget (₹"
                    + userBudget + ") and the ₹" + highValueThreshold
                    + " threshold. Explicit extra confirmation is required.";
        } else if (requiresHighValue) {
            message = "High-value order: total ₹" + safeTotal + " exceeds ₹" + highValueThreshold
                    + ". Please confirm explicitly before placing this order.";
        } else if (!withinUserBudget) {
            message = "Budget alert: total ₹" + safeTotal + " is ₹" + remaining.abs()
                    + " above your saved budget of ₹" + userBudget + ".";
        } else if (hasUserBudget) {
            message = "Within budget: ₹" + remaining + " remaining from your ₹" + userBudget + " budget.";
        } else {
            message = "No personal budget limit set; high-value confirmation applies above ₹"
                    + highValueThreshold + ".";
        }

        return new BudgetAssessment(
                safeTotal,
                userBudget,
                remaining,
                withinUserBudget,
                requiresHighValue,
                highValueThreshold,
                message
        );
    }

    public BigDecimal getHighValueThreshold() {
        return highValueThreshold;
    }

    public record BudgetAssessment(
            BigDecimal totalAmount,
            BigDecimal userBudget,
            BigDecimal remainingBudget,
            boolean withinUserBudget,
            boolean requiresHighValueConfirmation,
            BigDecimal highValueThreshold,
            String message
    ) {}
}
