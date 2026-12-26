package com.twiggy.genie.common;

import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.Locale;

/**
 * Competition dietary types enforced across auth, profiles, eval tokens, menus, and safeguards.
 */
public enum DietType {
    VEG("veg"),
    JAIN("jain"),
    EGGETARIAN("eggetarian"),
    NONVEG("nonveg");

    private final String value;

    DietType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static DietType fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Diet must be one of: veg, jain, eggetarian, nonveg");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(d -> d.value.equals(normalized))
                .findFirst()
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "Unsupported diet '" + raw + "'. Allowed values: veg, jain, eggetarian, nonveg"
                ));
    }
}
