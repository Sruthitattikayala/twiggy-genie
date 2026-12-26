package com.twiggy.genie.commerce;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record MenuItemDto(
        String id,
        UUID dbId,
        String restaurantId,
        String restaurantName,
        String name,
        String dietType,
        boolean jainFriendly,
        Integer spiceLevel,
        BigDecimal price,
        Integer prepMinutes,
        BigDecimal rating,
        List<String> allergens,
        boolean ingredientsVerified,
        boolean isAvailable,
        int estimatedMinutes
) {}
