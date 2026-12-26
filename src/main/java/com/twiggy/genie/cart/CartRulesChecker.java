
package com.twiggy.genie.cart;

import com.twiggy.genie.common.ApiException;
import com.twiggy.genie.common.DietType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class CartRulesChecker {

    // Existing behavior: enforce both diet and allergen restrictions.
    public void assertDietAndAllergenSafe(
            String dietRaw,
            Set<String> allergens,
            String dishExternalId,
            String dishName,
            String dishDietType,
            boolean dishJainFriendly,
            List<String> dishAllergens
    ) {
        assertDietAndAllergenSafe(
                dietRaw,
                allergens,
                dishExternalId,
                dishName,
                dishDietType,
                dishJainFriendly,
                dishAllergens,
                true,
                true
        );
    }

    // Backward-compatible overload.
    public void assertDietAndAllergenSafe(
            String dietRaw,
            Set<String> allergens,
            String dishExternalId,
            String dishName,
            String dishDietType,
            boolean dishJainFriendly,
            List<String> dishAllergens,
            boolean enforceDiet
    ) {
        assertDietAndAllergenSafe(
                dietRaw,
                allergens,
                dishExternalId,
                dishName,
                dishDietType,
                dishJainFriendly,
                dishAllergens,
                enforceDiet,
                true
        );
    }

    // New method: diet and allergen checks can be controlled independently.
    public void assertDietAndAllergenSafe(
            String dietRaw,
            Set<String> recipientAllergens,
            String dishExternalId,
            String dishName,
            String dishDietType,
            boolean dishJainFriendly,
            List<String> dishAllergens,
            boolean enforceDiet,
            boolean enforceAllergens
    ) {
        if (enforceDiet) {
            assertDietSafe(
                    dietRaw,
                    dishExternalId,
                    dishName,
                    dishDietType,
                    dishJainFriendly
            );
        }

        if (enforceAllergens) {
            assertAllergenSafe(
                    recipientAllergens,
                    dishExternalId,
                    dishName,
                    dishAllergens
            );
        }
    }

    public void assertAllergenSafe(
            Set<String> recipientAllergens,
            String dishExternalId,
            String dishName,
            List<String> dishAllergens
    ) {
        if (recipientAllergens == null || recipientAllergens.isEmpty()
                || dishAllergens == null || dishAllergens.isEmpty()) {
            return;
        }

        Set<String> normalizedAllergens = recipientAllergens.stream()
                .filter(a -> a != null && !a.isBlank())
                .map(a -> a.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        List<String> conflicts = dishAllergens.stream()
                .filter(a -> a != null
                        && normalizedAllergens.contains(
                        a.trim().toLowerCase(Locale.ROOT)
                ))
                .sorted()
                .toList();

        if (!conflicts.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Allergen conflict: '" + dishName + "' ("
                            + dishExternalId + ") contains "
                            + String.join(", ", conflicts) + "."
            );
        }
    }

    public void assertDietSafe(
            String dietRaw,
            String dishExternalId,
            String dishName,
            String dishDietType,
            boolean dishJainFriendly
    ) {
        DietType diet = DietType.fromValue(
                dietRaw != null ? dietRaw : "veg"
        );

        String dishDiet = dishDietType != null
                ? dishDietType.trim().toLowerCase(Locale.ROOT)
                : "";

        boolean dietOk = switch (diet) {
            case JAIN -> dishJainFriendly && "veg".equals(dishDiet);
            case VEG -> "veg".equals(dishDiet) || "jain".equals(dishDiet);
            case EGGETARIAN -> "veg".equals(dishDiet)
                    || "jain".equals(dishDiet)
                    || "eggetarian".equals(dishDiet);
            case NONVEG -> true;
        };

        if (!dietOk) {
            String reason = diet == DietType.JAIN
                    ? "not marked Jain-friendly"
                    : "dish diet is '" + dishDiet + "'";

            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Diet conflict: '" + dishName + "' ("
                            + dishExternalId + ") violates the "
                            + diet.getValue()
                            + " preference (" + reason + ")."
            );
        }
    }

    public String unverifiedIngredientNotice(
            String dishName,
            String dishExternalId,
            boolean verified
    ) {
        if (verified) {
            return null;
        }

        return "Ingredient list is not verified for '" + dishName
                + "' (" + dishExternalId
                + "); allergen safety cannot be guaranteed beyond listed tags.";
    }
}
