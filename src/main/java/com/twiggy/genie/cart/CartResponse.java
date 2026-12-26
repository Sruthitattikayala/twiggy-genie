package com.twiggy.genie.cart;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CartResponse(
        UUID cartId,
        String restaurantId,
        UUID restaurantDbId,
        String restaurantName,
        Boolean restaurantOpen,
        List<CartItemDto> items,
        BigDecimal subtotal,
        BigDecimal deliveryFee,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        BigDecimal userBudget,
        Boolean withinUserBudget,
        boolean requiresHighValueConfirmation,
        List<String> safetyNotices
) {}
