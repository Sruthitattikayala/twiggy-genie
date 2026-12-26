package com.twiggy.genie.user;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

public record ProfileResponse(
        UUID id,
        String fullName,
        String email,
        String role,
        String deliveryAddress,
        String city,
        String diet,
        Set<String> allergens,
        BigDecimal defaultBudget,
        OffsetDateTime updatedAt
) {}
