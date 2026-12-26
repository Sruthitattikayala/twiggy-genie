package com.twiggy.genie.cart;

import jakarta.validation.constraints.Min;

public record UpdateCartItemRequest(
        @Min(value = 0, message = "quantity must be 0 or greater")
        int quantity
) {}
