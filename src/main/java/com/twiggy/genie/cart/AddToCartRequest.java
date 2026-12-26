
package com.twiggy.genie.cart;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.Locale;

public record AddToCartRequest(
        @NotBlank(message = "dishId is required (e.g. D0001)")
        String dishId,

        @Min(value = 1, message = "quantity must be at least 1")
        int quantity,

        @Pattern(
                regexp = "SELF|OTHER",
                message = "recipientType must be SELF or OTHER"
        )
        String recipientType
) {
        public AddToCartRequest {
                recipientType = recipientType == null || recipientType.isBlank()
                        ? "SELF"
                        : recipientType.trim().toUpperCase(Locale.ROOT);
        }
}
