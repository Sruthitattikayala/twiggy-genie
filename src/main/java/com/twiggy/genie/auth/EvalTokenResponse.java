package com.twiggy.genie.auth;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

public record EvalTokenResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        UUID userId,
        String diet,
        Set<String> allergens,
        String city,
        BigDecimal budget
) {}
