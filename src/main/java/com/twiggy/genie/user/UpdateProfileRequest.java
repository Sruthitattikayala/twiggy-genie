package com.twiggy.genie.user;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Set;

public record UpdateProfileRequest(
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
        String fullName,

        @Size(max = 500, message = "Delivery address must be at most 500 characters")
        String deliveryAddress,

        @Size(max = 100, message = "City must be at most 100 characters")
        String city,

        String diet,

        Set<String> allergens,

        @DecimalMin(value = "0.01", message = "Default budget must be greater than zero")
        BigDecimal defaultBudget
) {}
