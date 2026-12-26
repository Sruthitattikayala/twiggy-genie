package com.twiggy.genie.auth;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Competition evaluation token request:
 * { "diet": "veg", "allergens": ["peanut", "dairy"], "city": "Hyderabad", "budget": 500 }
 */
public record EvalTokenRequest(
        @NotBlank(message = "Diet is required (veg, jain, eggetarian, nonveg)")
        String diet,

        Set<String> allergens,

        @Size(max = 100, message = "City must be at most 100 characters")
        String city,

        @DecimalMin(value = "0.01", message = "Budget must be greater than zero")
        BigDecimal budget
) {}
