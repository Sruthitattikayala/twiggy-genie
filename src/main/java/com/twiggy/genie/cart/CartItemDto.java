
package com.twiggy.genie.cart;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CartItemDto(
        String dishId,
        UUID dishDbId,
        String name,
        String dietType,
        boolean jainFriendly,
        List<String> allergens,
        boolean ingredientsVerified,
        BigDecimal unitPrice,
        int quantity,
        BigDecimal lineTotal,
        int prepMinutes,
        String recipientType
) {}
