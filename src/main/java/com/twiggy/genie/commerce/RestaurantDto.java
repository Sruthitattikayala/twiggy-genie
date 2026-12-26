package com.twiggy.genie.commerce;

import java.math.BigDecimal;
import java.util.UUID;

public record RestaurantDto(
        String id,
        UUID dbId,
        String name,
        String city,
        String cuisine,
        String description,
        BigDecimal rating,
        String openHours,
        boolean isOpen,
        Integer priceBand,
        BigDecimal deliveryFee,
        Integer avgPrepMinutes,
        double distanceKm,
        int estimatedMinutes,
        BigDecimal lat,
        BigDecimal lng
) {}
