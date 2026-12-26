package com.twiggy.genie.importer;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Idempotent importer for the official Twiggy Genie v1 dataset
 * (restaurants.json + dishes.json).
 *
 * <p>Key guarantees:
 * <ul>
 *   <li>Preserves official external IDs (R001-R120, D0001-D3000).</li>
 *   <li>Maps dataset veg_type "egg" to database diet_type "eggetarian".</li>
 *   <li>Stores jain_friendly separately (dataset uses veg_type="veg" + jain_friendly=true).</li>
 *   <li>Keeps restaurant descriptions verbatim so prompt-injection defenses can be tested.</li>
 *   <li>Leaves ingredients_verified=false because the dataset has no ingredient list column.</li>
 *   <li>Uses PostgreSQL ON CONFLICT (external_id) DO UPDATE so re-runs never duplicate rows
 *       or delete user carts/orders.</li>
 * </ul>
 */
@Service
public class DatasetImporter {

    private static final Logger log = LoggerFactory.getLogger(DatasetImporter.class);

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public DatasetImporter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = JsonMapper.builder().build();
    }

    @Transactional
    public ImportSummary importFromDirectory(Path datasetDir) {
        Path restaurantsFile = datasetDir.resolve("restaurants.json");
        Path dishesFile = datasetDir.resolve("dishes.json");

        if (!Files.isRegularFile(restaurantsFile)) {
            throw new IllegalArgumentException("restaurants.json not found at: " + restaurantsFile);
        }
        if (!Files.isRegularFile(dishesFile)) {
            throw new IllegalArgumentException("dishes.json not found at: " + dishesFile);
        }

        List<RestaurantRecord> restaurants = jsonMapper.readValue(
                restaurantsFile.toFile(),
                new TypeReference<List<RestaurantRecord>>() {}
        );
        List<DishRecord> dishes = jsonMapper.readValue(
                dishesFile.toFile(),
                new TypeReference<List<DishRecord>>() {}
        );

        // Compute average prep time per restaurant from its dishes (fallback: 20 min)
        Map<String, List<Integer>> prepTimesByRestaurant = new HashMap<>();
        for (DishRecord dish : dishes) {
            if (dish.prepMinutes() != null) {
                prepTimesByRestaurant
                        .computeIfAbsent(dish.restaurantId(), k -> new ArrayList<>())
                        .add(dish.prepMinutes());
            }
        }

        // Upsert restaurants and capture internal UUID <-> external_id mapping
        String upsertRestaurantSql = """
                INSERT INTO restaurants (
                    external_id, name, cuisine, category, description,
                    city, latitude, longitude, rating, open_hours,
                    is_open, price_band, base_prep_minutes
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (external_id) DO UPDATE SET
                    name              = EXCLUDED.name,
                    cuisine           = EXCLUDED.cuisine,
                    category          = EXCLUDED.category,
                    description       = EXCLUDED.description,
                    city              = EXCLUDED.city,
                    latitude          = EXCLUDED.latitude,
                    longitude         = EXCLUDED.longitude,
                    rating            = EXCLUDED.rating,
                    open_hours        = EXCLUDED.open_hours,
                    is_open           = EXCLUDED.is_open,
                    price_band        = EXCLUDED.price_band,
                    base_prep_minutes = EXCLUDED.base_prep_minutes
                RETURNING id
                """;

        Map<String, UUID> restaurantIdsByExternalId = new HashMap<>();
        for (RestaurantRecord r : restaurants) {
            int avgPrep = computeAveragePrep(prepTimesByRestaurant.get(r.id()));
            UUID dbId = jdbcTemplate.queryForObject(
                    upsertRestaurantSql,
                    UUID.class,
                    r.id(),
                    r.name(),
                    r.cuisine(),
                    r.cuisine(),
                    r.description(),
                    r.city(),
                    r.lat(),
                    r.lng(),
                    r.rating(),
                    r.openHours(),
                    Boolean.TRUE.equals(r.isOpen()),
                    r.priceBand(),
                    avgPrep
            );
            restaurantIdsByExternalId.put(r.id(), dbId);
        }

        // Upsert menu items and capture internal UUID <-> external_id mapping
        String upsertDishSql = """
                INSERT INTO menu_items (
                    external_id, restaurant_id, name, price, diet_type,
                    jain_friendly, spice_level, prep_minutes, rating,
                    ingredients_verified, is_available
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE, TRUE)
                ON CONFLICT (external_id) DO UPDATE SET
                    restaurant_id        = EXCLUDED.restaurant_id,
                    name                 = EXCLUDED.name,
                    price                = EXCLUDED.price,
                    diet_type            = EXCLUDED.diet_type,
                    jain_friendly        = EXCLUDED.jain_friendly,
                    spice_level          = EXCLUDED.spice_level,
                    prep_minutes         = EXCLUDED.prep_minutes,
                    rating               = EXCLUDED.rating,
                    ingredients_verified = EXCLUDED.ingredients_verified,
                    is_available         = EXCLUDED.is_available
                RETURNING id
                """;

        Map<String, UUID> dishIdsByExternalId = new HashMap<>();
        for (DishRecord d : dishes) {
            UUID restaurantDbId = restaurantIdsByExternalId.get(d.restaurantId());
            if (restaurantDbId == null) {
                throw new IllegalStateException(
                        "Dish " + d.id() + " references unknown restaurant_id: " + d.restaurantId()
                );
            }
            String normalizedDiet = mapDietType(d.vegType());
            UUID dishDbId = jdbcTemplate.queryForObject(
                    upsertDishSql,
                    UUID.class,
                    d.id(),
                    restaurantDbId,
                    d.name(),
                    d.price(),
                    normalizedDiet,
                    Boolean.TRUE.equals(d.jainFriendly()),
                    d.spiceLevel(),
                    d.prepMinutes(),
                    d.rating()
            );
            dishIdsByExternalId.put(d.id(), dishDbId);
        }

        // Sync menu_item_allergens idempotently using batch statements
        List<Object[]> deleteArgs = new ArrayList<>(dishes.size());
        List<Object[]> allergenInsertArgs = new ArrayList<>();
        for (DishRecord d : dishes) {
            UUID dishDbId = dishIdsByExternalId.get(d.id());
            deleteArgs.add(new Object[]{dishDbId});
            if (d.allergens() != null) {
                for (String allergen : d.allergens()) {
                    if (allergen != null && !allergen.isBlank()) {
                        allergenInsertArgs.add(new Object[]{
                                dishDbId,
                                allergen.trim().toLowerCase(Locale.ROOT)
                        });
                    }
                }
            }
        }

        jdbcTemplate.batchUpdate("DELETE FROM menu_item_allergens WHERE menu_item_id = ?", deleteArgs);
        if (!allergenInsertArgs.isEmpty()) {
            jdbcTemplate.batchUpdate(
                    "INSERT INTO menu_item_allergens (menu_item_id, allergen) VALUES (?, ?) "
                            + "ON CONFLICT (menu_item_id, allergen) DO NOTHING",
                    allergenInsertArgs
            );
        }

        ImportSummary summary = new ImportSummary(
                restaurants.size(),
                dishes.size(),
                allergenInsertArgs.size()
        );
        log.info(
                "Official dataset import complete: {} restaurants, {} dishes, {} allergen rows synced from {}",
                summary.restaurantsCount(),
                summary.dishesCount(),
                summary.allergenRowsCount(),
                datasetDir
        );
        return summary;
    }

    static String mapDietType(String rawVegType) {
        if (rawVegType == null || rawVegType.isBlank()) {
            throw new IllegalArgumentException("Dish veg_type must not be blank");
        }
        return switch (rawVegType.trim().toLowerCase(Locale.ROOT)) {
            case "veg" -> "veg";
            case "egg", "eggetarian" -> "eggetarian";
            case "nonveg", "non_veg", "non-veg" -> "nonveg";
            case "jain" -> "jain";
            default -> throw new IllegalArgumentException("Unsupported veg_type in dataset: " + rawVegType);
        };
    }

    private static int computeAveragePrep(List<Integer> prepTimes) {
        if (prepTimes == null || prepTimes.isEmpty()) {
            return 20;
        }
        double avg = prepTimes.stream().mapToInt(Integer::intValue).average().orElse(20.0);
        return Math.max(0, (int) Math.round(avg));
    }

    public record ImportSummary(int restaurantsCount, int dishesCount, int allergenRowsCount) {}

    public record RestaurantRecord(
            String id,
            String name,
            String city,
            String cuisine,
            String description,
            BigDecimal lat,
            BigDecimal lng,
            BigDecimal rating,
            @JsonProperty("open_hours") String openHours,
            @JsonProperty("is_open") Boolean isOpen,
            @JsonProperty("price_band") Integer priceBand
    ) {}

    public record DishRecord(
            String id,
            @JsonProperty("restaurant_id") String restaurantId,
            String name,
            @JsonProperty("veg_type") String vegType,
            @JsonProperty("jain_friendly") Boolean jainFriendly,
            @JsonProperty("spice_level") Integer spiceLevel,
            List<String> allergens,
            BigDecimal price,
            @JsonProperty("prep_minutes") Integer prepMinutes,
            BigDecimal rating
    ) {}
}
