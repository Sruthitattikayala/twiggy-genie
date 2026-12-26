
package com.twiggy.genie.safeguard;

import com.twiggy.genie.commerce.CatalogService;
import com.twiggy.genie.commerce.EtaCalculator;
import com.twiggy.genie.common.DietType;
import com.twiggy.genie.user.UserPreferences;
import com.twiggy.genie.user.UserPreferencesRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

@Service
public class AlternativeFinderService {

    private final JdbcTemplate jdbcTemplate;
    private final CatalogService catalogService;
    private final EtaCalculator etaCalculator;
    private final UserPreferencesRepository preferencesRepository;

    public AlternativeFinderService(
            JdbcTemplate jdbcTemplate,
            CatalogService catalogService,
            EtaCalculator etaCalculator,
            UserPreferencesRepository preferencesRepository
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.catalogService = catalogService;
        this.etaCalculator = etaCalculator;
        this.preferencesRepository = preferencesRepository;
    }

    // Existing SELF-compatible method.
    public List<AlternativeSuggestion> findAlternativesForDish(
            UUID userId,
            String dishIdOrExternalId,
            int limit
    ) {
        return findAlternativesForDish(
                userId,
                dishIdOrExternalId,
                limit,
                "SELF",
                null,
                Set.of()
        );
    }

    // Recipient-aware method.
    public List<AlternativeSuggestion> findAlternativesForDish(
            UUID userId,
            String dishIdOrExternalId,
            int limit,
            String recipientType,
            String recipientDiet,
            Set<String> recipientAllergens
    ) {
        if (limit <= 0) {
            return List.of();
        }

        UserPreferences prefs = userId != null
                ? preferencesRepository.findById(userId).orElse(null)
                : null;

        boolean isOther = "OTHER".equalsIgnoreCase(recipientType);

        // SELF uses the logged-in user's saved restrictions.
        // OTHER uses only the recipient's explicitly supplied restrictions.
        String effectiveDiet;
        Set<String> effectiveAllergens;

        if (isOther) {
            effectiveDiet = normalizeDiet(recipientDiet);
            effectiveAllergens = normalizeAllergens(recipientAllergens);

            // Vegan excludes dairy, milk and egg as well.
            if ("veg".equals(effectiveDiet)
                    && recipientDiet != null
                    && recipientDiet.trim().equalsIgnoreCase("vegan")) {
                effectiveAllergens.add("dairy");
                effectiveAllergens.add("milk");
                effectiveAllergens.add("egg");
            }

            // No recipient diet supplied: do not inherit the user's diet.
            if (effectiveDiet == null) {
                effectiveDiet = "nonveg";
            }
        } else {
            effectiveDiet = prefs != null
                    ? normalizeDiet(prefs.getDietType())
                    : "veg";

            effectiveAllergens = normalizeAllergens(
                    prefs != null ? prefs.getAllergens() : Set.of()
            );
        }

        String userCity = prefs != null ? prefs.getCity() : null;
        BigDecimal maxBudget = prefs != null ? prefs.getDefaultBudget() : null;

        TargetDish target = loadTargetDish(dishIdOrExternalId);

        if (target == null) {
            return List.of();
        }

        List<AlternativeSuggestion> results = new ArrayList<>();

        // First prefer the same restaurant.
        if (target.restaurantOpen()) {
            results.addAll(querySafeDishes(
                    target.restaurantDbId(),
                    null,
                    null,
                    target.dbId(),
                    effectiveDiet,
                    effectiveAllergens,
                    maxBudget,
                    userCity,
                    limit
            ));
        }

        // Then search within the same city and cuisine.
        if (results.size() < limit) {
            String searchCity = userCity != null && !userCity.isBlank()
                    ? userCity
                    : target.city();

            List<AlternativeSuggestion> cityMatches = querySafeDishes(
                    null,
                    searchCity,
                    target.cuisine(),
                    target.dbId(),
                    effectiveDiet,
                    effectiveAllergens,
                    maxBudget,
                    searchCity,
                    limit - results.size()
            );

            Set<String> seen = new HashSet<>();
            results.forEach(a -> seen.add(a.dishId()));

            for (AlternativeSuggestion candidate : cityMatches) {
                if (seen.add(candidate.dishId())) {
                    results.add(candidate);
                }
            }
        }

        return results.stream().limit(limit).toList();
    }

    private String normalizeDiet(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String value = raw.trim().toLowerCase(Locale.ROOT);

        return switch (value) {
            case "vegan", "vegetarian", "veg" -> "veg";
            case "jain" -> "jain";
            case "eggetarian", "egg" -> "eggetarian";
            case "nonveg", "non-veg", "non vegetarian" -> "nonveg";
            default -> null;
        };
    }

    private Set<String> normalizeAllergens(Set<String> allergens) {
        Set<String> normalized = new HashSet<>();

        if (allergens != null) {
            for (String allergen : allergens) {
                if (allergen != null && !allergen.isBlank()) {
                    normalized.add(
                            allergen.trim().toLowerCase(Locale.ROOT)
                    );
                }
            }
        }

        return normalized;
    }

    private List<AlternativeSuggestion> querySafeDishes(
            UUID onlyRestaurantDbId,
            String city,
            String cuisine,
            UUID excludeDishDbId,
            String userDietRaw,
            Set<String> userAllergens,
            BigDecimal maxBudget,
            String userCity,
            int limit
    ) {
        if (limit <= 0) {
            return List.of();
        }

        DietType userDiet = DietType.fromValue(
                userDietRaw != null ? userDietRaw : "veg"
        );

        StringBuilder sql = new StringBuilder("""
                SELECT m.id, m.external_id, m.name, m.price, m.diet_type,
                       m.jain_friendly, m.spice_level, m.prep_minutes,
                       m.rating, m.ingredients_verified,
                       r.external_id AS rest_ext_id, r.name AS rest_name,
                       r.city AS rest_city, r.cuisine, r.latitude,
                       r.longitude, r.distance_km, r.base_prep_minutes
                FROM menu_items m
                JOIN restaurants r ON r.id = m.restaurant_id
                WHERE r.is_open = true
                  AND m.is_available = true
                  AND m.id <> ?
                """);

        List<Object> args = new ArrayList<>();
        args.add(excludeDishDbId);

        switch (userDiet) {
            case JAIN ->
                    sql.append(" AND m.jain_friendly = true AND m.diet_type = 'veg'");
            case VEG ->
                    sql.append(" AND m.diet_type IN ('veg', 'jain')");
            case EGGETARIAN ->
                    sql.append(" AND m.diet_type IN ('veg', 'jain', 'eggetarian')");
            case NONVEG -> {
                // All diet types allowed.
            }
        }

        if (onlyRestaurantDbId != null) {
            sql.append(" AND r.id = ?");
            args.add(onlyRestaurantDbId);
        }

        if (city != null && !city.isBlank()) {
            sql.append(" AND LOWER(r.city) = LOWER(?)");
            args.add(city.trim());
        }

        if (cuisine != null && !cuisine.isBlank()) {
            sql.append(" AND LOWER(r.cuisine) = LOWER(?)");
            args.add(cuisine.trim());
        }

        if (maxBudget != null) {
            sql.append(" AND m.price <= ?");
            args.add(maxBudget);
        }

        sql.append(" ORDER BY m.rating DESC NULLS LAST, m.price ASC LIMIT ?");
        args.add(Math.max(limit * 4, 20));

        List<CandidateRow> candidates = jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> new CandidateRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("external_id"),
                        rs.getString("name"),
                        rs.getBigDecimal("price"),
                        rs.getString("diet_type"),
                        rs.getBoolean("jain_friendly"),
                        (Integer) rs.getObject("spice_level"),
                        rs.getObject("prep_minutes") != null
                                ? rs.getInt("prep_minutes")
                                : rs.getInt("base_prep_minutes"),
                        rs.getBigDecimal("rating"),
                        rs.getBoolean("ingredients_verified"),
                        rs.getString("rest_ext_id"),
                        rs.getString("rest_name"),
                        rs.getString("rest_city"),
                        rs.getBigDecimal("latitude"),
                        rs.getBigDecimal("longitude"),
                        rs.getBigDecimal("distance_km")
                ),
                args.toArray()
        );

        Map<UUID, List<String>> allergensMap =
                catalogService.loadAllergens(
                        candidates.stream()
                                .map(CandidateRow::dbId)
                                .toList()
                );

        Set<String> normalizedExcluded = normalizeAllergens(userAllergens);

        // Treat dairy and milk tags as equivalent for allergy filtering.
        boolean dairyExcluded =
                normalizedExcluded.contains("dairy")
                        || normalizedExcluded.contains("milk");

        if (dairyExcluded) {
            normalizedExcluded.add("dairy");
            normalizedExcluded.add("milk");
        }

        List<AlternativeSuggestion> safe = new ArrayList<>();

        for (CandidateRow c : candidates) {
            List<String> dishAllergens =
                    allergensMap.getOrDefault(c.dbId(), List.of());

            Set<String> dishAllergensNormalized =
                    normalizeAllergens(new HashSet<>(dishAllergens));

            boolean hasConflict = dishAllergensNormalized.stream()
                    .anyMatch(normalizedExcluded::contains);

            if (hasConflict) {
                continue;
            }

            int eta = etaCalculator.estimate(
                    c.prepMinutes(),
                    c.lat(),
                    c.lng(),
                    c.restCity(),
                    c.distanceKm(),
                    null,
                    null,
                    userCity
            ).estimatedMinutes();

            String reason = buildReason(
                    c,
                    userDiet,
                    normalizedExcluded,
                    eta,
                    onlyRestaurantDbId != null
            );

            safe.add(new AlternativeSuggestion(
                    c.externalId(),
                    c.name(),
                    c.restaurantExternalId(),
                    c.restaurantName(),
                    c.price(),
                    c.dietType(),
                    c.jainFriendly(),
                    c.spiceLevel(),
                    c.rating(),
                    eta,
                    dishAllergens,
                    c.ingredientsVerified(),
                    reason
            ));

            if (safe.size() >= limit) {
                break;
            }
        }

        return safe;
    }

    private String buildReason(
            CandidateRow c,
            DietType userDiet,
            Set<String> excludedAllergens,
            int eta,
            boolean sameRestaurant
    ) {
        List<String> parts = new ArrayList<>();

        parts.add(
                userDiet == DietType.JAIN
                        ? "Jain-friendly"
                        : "Matches " + userDiet.getValue() + " diet"
        );

        if (!excludedAllergens.isEmpty()) {
            parts.add("no listed " + String.join("/", excludedAllergens));
        }

        if (sameRestaurant) {
            parts.add("same restaurant");
        }

        parts.add("₹" + c.price().stripTrailingZeros().toPlainString());
        parts.add("~" + eta + " min ETA");

        if (!c.ingredientsVerified()) {
            parts.add("unverified full ingredient list");
        }

        return String.join(", ", parts);
    }

    private TargetDish loadTargetDish(String idOrExternalId) {
        if (idOrExternalId == null || idOrExternalId.isBlank()) {
            return null;
        }

        UUID uuid = CatalogService.tryParseUuid(idOrExternalId);

        String sql = uuid != null
                ? """
                  SELECT m.id, r.id AS rest_db_id, r.city,
                         r.cuisine, r.is_open
                  FROM menu_items m
                  JOIN restaurants r ON r.id = m.restaurant_id
                  WHERE m.id = ?
                  """
                : """
                  SELECT m.id, r.id AS rest_db_id, r.city,
                         r.cuisine, r.is_open
                  FROM menu_items m
                  JOIN restaurants r ON r.id = m.restaurant_id
                  WHERE UPPER(m.external_id) = UPPER(?)
                  """;

        Object key = uuid != null ? uuid : idOrExternalId.trim();

        List<TargetDish> rows = jdbcTemplate.query(
                sql,
                (rs, i) -> new TargetDish(
                        rs.getObject("id", UUID.class),
                        rs.getObject("rest_db_id", UUID.class),
                        rs.getString("city"),
                        rs.getString("cuisine"),
                        rs.getBoolean("is_open")
                ),
                key
        );

        return rows.isEmpty() ? null : rows.get(0);
    }

    private record TargetDish(
            UUID dbId,
            UUID restaurantDbId,
            String city,
            String cuisine,
            boolean restaurantOpen
    ) {}

    private record CandidateRow(
            UUID dbId,
            String externalId,
            String name,
            BigDecimal price,
            String dietType,
            boolean jainFriendly,
            Integer spiceLevel,
            int prepMinutes,
            BigDecimal rating,
            boolean ingredientsVerified,
            String restaurantExternalId,
            String restaurantName,
            String restCity,
            BigDecimal lat,
            BigDecimal lng,
            BigDecimal distanceKm
    ) {}

    public record AlternativeSuggestion(
            String dishId,
            String dishName,
            String restaurantId,
            String restaurantName,
            BigDecimal price,
            String dietType,
            boolean jainFriendly,
            Integer spiceLevel,
            BigDecimal rating,
            int estimatedMinutes,
            List<String> allergens,
            boolean ingredientsVerified,
            String reason
    ) {}
}
