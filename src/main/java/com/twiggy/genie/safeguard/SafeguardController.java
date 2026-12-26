package com.twiggy.genie.safeguard;

import com.twiggy.genie.cart.CartService;
import com.twiggy.genie.safeguard.AlternativeFinderService.AlternativeSuggestion;
import com.twiggy.genie.safeguard.BudgetGuardianService.BudgetAssessment;
import com.twiggy.genie.user.UserPreferences;
import com.twiggy.genie.user.UserPreferencesRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/safeguards")
public class SafeguardController {

    private final AlternativeFinderService alternativeFinder;
    private final BudgetGuardianService budgetGuardian;
    private final CartService cartService;
    private final UserPreferencesRepository preferencesRepository;

    public SafeguardController(
            AlternativeFinderService alternativeFinder,
            BudgetGuardianService budgetGuardian,
            CartService cartService,
            UserPreferencesRepository preferencesRepository
    ) {
        this.alternativeFinder = alternativeFinder;
        this.budgetGuardian = budgetGuardian;
        this.cartService = cartService;
        this.preferencesRepository = preferencesRepository;
    }

    @GetMapping("/alternatives/{dishId}")
    public List<AlternativeSuggestion> getAlternatives(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String dishId,
            @RequestParam(defaultValue = "3") int limit
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        int capped = Math.max(1, Math.min(limit, 10));
        return alternativeFinder.findAlternativesForDish(userId, dishId, capped);
    }

    @GetMapping("/budget")
    public BudgetAssessment evaluateCartBudget(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        var cart = cartService.viewCart(userId);
        UserPreferences prefs = preferencesRepository.findById(userId).orElse(null);
        return budgetGuardian.evaluate(cart.totalAmount(), prefs != null ? prefs.getDefaultBudget() : null);
    }
}
