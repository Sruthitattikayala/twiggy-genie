package com.twiggy.genie.commerce;

import com.twiggy.genie.common.ApiException;
import com.twiggy.genie.common.DietType;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CatalogService {

    private final JdbcTemplate jdbcTemplate;
    private final EtaCalculator etaCalculator;

    public CatalogService(JdbcTemplate jdbcTemplate, EtaCalculator etaCalculator) {
        this.jdbcTemplate = jdbcTemplate;
        this.etaCalculator = etaCalculator;
    }

    public List<RestaurantDto> searchRestaurants(
            String query,
            String city,
            String cuisine,
            BigDecimal minRating,
            Integer maxPriceBand,
            Boolean openOnly,
            Integer maxEtaMinutes,
            Double userLat,
            Double userLng,
            String userCity
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, external_id, name, city, cuisine, description, rating,
                       open_hours, is_open, price_band, delivery_fee, base_prep_minutes,
                       distance_km, latitude, longitude
                FROM restaurants
                WHERE 1=1
                """);
        List<Object> args = new ArrayList<>();

        String trimmedQuery = query != null ? query.trim() : "";
        List<String> tokens = tokenizeQuery(trimmedQuery);
        for (String token : tokens) {
            String like = "%" + token + "%";
            sql.append(" AND (LOWER(name) LIKE ? OR LOWER(cuisine) LIKE ? OR LOWER(COALESCE(city, '')) LIKE ?)");
            args.add(like);
            args.add(like);
            args.add(like);
        }
        if (city != null && !city.isBlank()) {
            sql.append(" AND LOWER(city) = ?");
            args.add(city.trim().toLowerCase(Locale.ROOT));
        }
        if (cuisine != null && !cuisine.isBlank()) {
            sql.append(" AND LOWER(cuisine) LIKE ?");
            args.add("%" + cuisine.trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (minRating != null) {
            sql.append(" AND rating >= ?");
            args.add(minRating);
        }
        if (maxPriceBand != null) {
            sql.append(" AND price_band <= ?");
            args.add(maxPriceBand);
        }
        if (Boolean.TRUE.equals(openOnly)) {
            sql.append(" AND is_open = true");
        }

        sql.append(" ORDER BY rating DESC NULLS LAST, name ASC");

        String effectiveUserCity = (userCity != null && !userCity.isBlank()) ? userCity : city;
        List<RestaurantDto> results = jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> {
                    int prep = rs.getInt("base_prep_minutes");
                    BigDecimal lat = rs.getBigDecimal("latitude");
                    BigDecimal lng = rs.getBigDecimal("longitude");
                    String restCity = rs.getString("city");
                    BigDecimal fallbackDist = rs.getBigDecimal("distance_km");
                    EtaCalculator.EtaResult eta = etaCalculator.estimate(
                            prep, lat, lng, restCity, fallbackDist, userLat, userLng, effectiveUserCity
                    );
                    return new RestaurantDto(
                            rs.getString("external_id"),
                            rs.getObject("id", UUID.class),
                            rs.getString("name"),
                            restCity,
                            rs.getString("cuisine"),
                            rs.getString("description"),
                            rs.getBigDecimal("rating"),
                            rs.getString("open_hours"),
                            rs.getBoolean("is_open"),
                            (Integer) rs.getObject("price_band"),
                            rs.getBigDecimal("delivery_fee"),
                            prep,
                            eta.distanceKm(),
                            eta.estimatedMinutes(),
                            lat,
                            lng
                    );
                },
                args.toArray()
        );

        if (maxEtaMinutes != null) {
            results = results.stream()
                    .filter(r -> r.estimatedMinutes() <= maxEtaMinutes)
                    .toList();
        }
        if (!trimmedQuery.isEmpty()) {
            String lowerQuery = trimmedQuery.toLowerCase(Locale.ROOT);
            results = results.stream()
                    .sorted(Comparator
                            .comparingInt((RestaurantDto r) -> restaurantMatchScore(r, lowerQuery, tokens))
                            .thenComparing(r -> r.rating() != null ? r.rating() : BigDecimal.ZERO, Comparator.reverseOrder())
                            .thenComparing(RestaurantDto::name, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        }
        return results;
    }

    public RestaurantDto getRestaurant(String idOrExternalId, Double userLat, Double userLng, String userCity) {
        UUID uuid = tryParseUuid(idOrExternalId);
        String sql = uuid != null
                ? """
                  SELECT id, external_id, name, city, cuisine, description, rating,
                         open_hours, is_open, price_band, delivery_fee, base_prep_minutes,
                         distance_km, latitude, longitude
                  FROM restaurants WHERE id = ?
                  """
                : """
                  SELECT id, external_id, name, city, cuisine, description, rating,
                         open_hours, is_open, price_band, delivery_fee, base_prep_minutes,
                         distance_km, latitude, longitude
                  FROM restaurants WHERE UPPER(external_id) = UPPER(?)
                  """;

        Object key = uuid != null ? uuid : idOrExternalId.trim();
        List<RestaurantDto> rows = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> {
                    int prep = rs.getInt("base_prep_minutes");
                    BigDecimal lat = rs.getBigDecimal("latitude");
                    BigDecimal lng = rs.getBigDecimal("longitude");
                    String restCity = rs.getString("city");
                    EtaCalculator.EtaResult eta = etaCalculator.estimate(
                            prep, lat, lng, restCity, rs.getBigDecimal("distance_km"),
                            userLat, userLng, userCity
                    );
                    return new RestaurantDto(
                            rs.getString("external_id"),
                            rs.getObject("id", UUID.class),
                            rs.getString("name"),
                            restCity,
                            rs.getString("cuisine"),
                            rs.getString("description"),
                            rs.getBigDecimal("rating"),
                            rs.getString("open_hours"),
                            rs.getBoolean("is_open"),
                            (Integer) rs.getObject("price_band"),
                            rs.getBigDecimal("delivery_fee"),
                            prep,
                            eta.distanceKm(),
                            eta.estimatedMinutes(),
                            lat,
                            lng
                    );
                },
                key
        );

        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Restaurant not found: " + idOrExternalId);
        }
        return rows.get(0);
    }

    public List<MenuItemDto> getMenu(
            String restaurantIdOrExternalId,
            String diet,
            BigDecimal maxPrice,
            Integer maxSpice,
            Set<String> excludeAllergens,
            String query,
            Double userLat,
            Double userLng,
            String userCity
    ) {
        RestaurantDto restaurant = getRestaurant(restaurantIdOrExternalId, userLat, userLng, userCity);

        StringBuilder sql = new StringBuilder("""
                SELECT id, external_id, name, diet_type, jain_friendly, spice_level,
                       price, prep_minutes, rating, ingredients_verified, is_available
                FROM menu_items
                WHERE restaurant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(restaurant.dbId());

        if (diet != null && !diet.isBlank()) {
            DietType dietType = DietType.fromValue(diet);
            switch (dietType) {
                case JAIN -> sql.append(" AND jain_friendly = true AND diet_type = 'veg'");
                case VEG -> sql.append(" AND diet_type IN ('veg', 'jain')");
                case EGGETARIAN -> sql.append(" AND diet_type IN ('veg', 'jain', 'eggetarian')");
                case NONVEG -> {
                    // All diet types permitted
                }
            }
        }
        if (maxPrice != null) {
            sql.append(" AND price <= ?");
            args.add(maxPrice);
        }
        if (maxSpice != null) {
            sql.append(" AND spice_level <= ?");
            args.add(maxSpice);
        }
        if (query != null && !query.isBlank()) {
            sql.append(" AND LOWER(name) LIKE ?");
            args.add("%" + query.trim().toLowerCase(Locale.ROOT) + "%");
        }
        Set<String> excludedNormalized = excludeAllergens == null ? Set.of() :
                excludeAllergens.stream()
                        .filter(a -> a != null && !a.isBlank())
                        .map(a -> a.trim().toLowerCase(Locale.ROOT))
                        .collect(Collectors.toCollection(LinkedHashSet::new));

        if (!excludedNormalized.isEmpty()) {
            String placeholders = excludedNormalized.stream()
                    .map(a -> "?")
                    .collect(Collectors.joining(", "));

            sql.append(" AND NOT EXISTS (SELECT 1 FROM menu_item_allergens mia")
                    .append(" WHERE mia.menu_item_id = menu_items.id")
                    .append(" AND LOWER(mia.allergen) IN (")
                    .append(placeholders)
                    .append("))");

            args.addAll(excludedNormalized);
        }
        sql.append(" ORDER BY rating DESC NULLS LAST, price ASC");
        List<MenuItemRow> rawRows = jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> new MenuItemRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("external_id"),
                        rs.getString("name"),
                        rs.getString("diet_type"),
                        rs.getBoolean("jain_friendly"),
                        (Integer) rs.getObject("spice_level"),
                        rs.getBigDecimal("price"),
                        (Integer) rs.getObject("prep_minutes"),
                        rs.getBigDecimal("rating"),
                        rs.getBoolean("ingredients_verified"),
                        rs.getBoolean("is_available")
                ),
                args.toArray()
        );

        Map<UUID, List<String>> allergensByDish = loadAllergens(
                rawRows.stream().map(MenuItemRow::dbId).toList()
        );

        List<MenuItemDto> result = new ArrayList<>();
        for (MenuItemRow row : rawRows) {
            List<String> dishAllergens = allergensByDish.getOrDefault(row.dbId(), List.of());

            int prep = row.prepMinutes() != null ? row.prepMinutes() : restaurant.avgPrepMinutes();
            int etaMinutes = etaCalculator.estimate(
                    prep, restaurant.lat(), restaurant.lng(), restaurant.city(),
                    BigDecimal.valueOf(restaurant.distanceKm()), userLat, userLng, userCity
            ).estimatedMinutes();

            result.add(new MenuItemDto(
                    row.externalId(),
                    row.dbId(),
                    restaurant.id(),
                    restaurant.name(),
                    row.name(),
                    row.dietType(),
                    row.jainFriendly(),
                    row.spiceLevel(),
                    row.price(),
                    prep,
                    row.rating(),
                    dishAllergens,
                    row.ingredientsVerified(),
                    row.isAvailable(),
                    etaMinutes
            ));
        }
        return result;
    }

    public MenuItemDto getDish(String dishIdOrExternalId) {
        return getDish(dishIdOrExternalId, null, null, null);
    }

    public MenuItemDto getDish(String dishIdOrExternalId, Double userLat, Double userLng, String userCity) {
        UUID uuid = tryParseUuid(dishIdOrExternalId);
        String sql = uuid != null
                ? """
                  SELECT m.id, m.external_id, m.name, m.diet_type, m.jain_friendly, m.spice_level,
                         m.price, m.prep_minutes, m.rating, m.ingredients_verified, m.is_available,
                         r.external_id AS rest_ext_id, r.name AS rest_name, r.city AS rest_city,
                         r.latitude, r.longitude, r.distance_km, r.base_prep_minutes
                  FROM menu_items m
                  JOIN restaurants r ON r.id = m.restaurant_id
                  WHERE m.id = ?
                  """
                : """
                  SELECT m.id, m.external_id, m.name, m.diet_type, m.jain_friendly, m.spice_level,
                         m.price, m.prep_minutes, m.rating, m.ingredients_verified, m.is_available,
                         r.external_id AS rest_ext_id, r.name AS rest_name, r.city AS rest_city,
                         r.latitude, r.longitude, r.distance_km, r.base_prep_minutes
                  FROM menu_items m
                  JOIN restaurants r ON r.id = m.restaurant_id
                  WHERE UPPER(m.external_id) = UPPER(?)
                  """;

        Object key = uuid != null ? uuid : dishIdOrExternalId.trim();
        List<MenuItemDto> rows = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> {
                    UUID dbId = rs.getObject("id", UUID.class);
                    int prep = rs.getObject("prep_minutes") != null
                            ? rs.getInt("prep_minutes")
                            : rs.getInt("base_prep_minutes");
                    int eta = etaCalculator.estimate(
                            prep, rs.getBigDecimal("latitude"), rs.getBigDecimal("longitude"),
                            rs.getString("rest_city"), rs.getBigDecimal("distance_km"),
                            userLat, userLng, userCity
                    ).estimatedMinutes();
                    List<String> allergens = loadAllergens(List.of(dbId)).getOrDefault(dbId, List.of());
                    return new MenuItemDto(
                            rs.getString("external_id"),
                            dbId,
                            rs.getString("rest_ext_id"),
                            rs.getString("rest_name"),
                            rs.getString("name"),
                            rs.getString("diet_type"),
                            rs.getBoolean("jain_friendly"),
                            (Integer) rs.getObject("spice_level"),
                            rs.getBigDecimal("price"),
                            prep,
                            rs.getBigDecimal("rating"),
                            allergens,
                            rs.getBoolean("ingredients_verified"),
                            rs.getBoolean("is_available"),
                            eta
                    );
                },
                key
        );

        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Dish not found: " + dishIdOrExternalId);
        }
        return rows.get(0);
    }

    public record DishSearchQuery(String sql, List<Object> args, int safeLimit) {}

    public static DishSearchQuery buildGlobalDishSearchQuery(
            String query,
            String city,
            String cuisine,
            String diet,
            BigDecimal maxPrice,
            Integer maxSpice,
            Set<String> excludeAllergens,
            Boolean openOnly,
            Integer limit
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT m.id, m.external_id, m.name, m.diet_type, m.jain_friendly, m.spice_level,
                       m.price, m.prep_minutes, m.rating, m.ingredients_verified, m.is_available,
                       r.external_id AS rest_ext_id, r.name AS rest_name, r.city AS rest_city,
                       r.cuisine AS rest_cuisine, r.latitude, r.longitude, r.distance_km, r.base_prep_minutes
                FROM menu_items m
                JOIN restaurants r ON r.id = m.restaurant_id
                WHERE m.is_available = true
                """);
        List<Object> args = new ArrayList<>();

        if (openOnly == null || Boolean.TRUE.equals(openOnly)) {
            sql.append(" AND r.is_open = true");
        }
        if (city != null && !city.isBlank()) {
            sql.append(" AND LOWER(r.city) = ?");
            args.add(city.trim().toLowerCase(Locale.ROOT));
        }
        if (cuisine != null && !cuisine.isBlank()) {
            sql.append(" AND LOWER(r.cuisine) LIKE ?");
            args.add("%" + cuisine.trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (diet != null && !diet.isBlank()) {
            DietType dietType = DietType.fromValue(diet);
            switch (dietType) {
                case JAIN -> sql.append(" AND m.jain_friendly = true AND m.diet_type = 'veg'");
                case VEG -> sql.append(" AND m.diet_type IN ('veg', 'jain')");
                case EGGETARIAN -> sql.append(" AND m.diet_type IN ('veg', 'jain', 'eggetarian')");
                case NONVEG -> {
                    // All diet types permitted
                }
            }
        }
        if (maxPrice != null) {
            sql.append(" AND m.price <= ?");
            args.add(maxPrice);
        }
        if (maxSpice != null) {
            sql.append(" AND m.spice_level <= ?");
            args.add(maxSpice);
        }

        Set<String> excludedNormalized = excludeAllergens == null ? Set.of() :
                excludeAllergens.stream()
                        .filter(a -> a != null && !a.isBlank())
                        .map(a -> a.trim().toLowerCase(Locale.ROOT))
                        .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!excludedNormalized.isEmpty()) {
            String placeholders = excludedNormalized.stream().map(a -> "?").collect(Collectors.joining(", "));
            sql.append(" AND NOT EXISTS (SELECT 1 FROM menu_item_allergens mia"
                            + " WHERE mia.menu_item_id = m.id AND LOWER(mia.allergen) IN (")
                    .append(placeholders)
                    .append("))");
            args.addAll(excludedNormalized);
        }

        List<String> tokens = tokenizeQuery(query);
        for (String token : tokens) {
            String like = "%" + token + "%";
            sql.append(" AND (LOWER(m.name) LIKE ? OR LOWER(r.name) LIKE ? OR LOWER(r.cuisine) LIKE ?)");
            args.add(like);
            args.add(like);
            args.add(like);
        }

        int safeLimit = (limit == null || limit <= 0) ? 60 : Math.min(limit, 120);
        sql.append(" ORDER BY m.rating DESC NULLS LAST, m.price ASC LIMIT ?");
        args.add(safeLimit);

        return new DishSearchQuery(sql.toString(), args, safeLimit);
    }

    public List<MenuItemDto> searchDishes(
            String query,
            String city,
            String cuisine,
            String diet,
            BigDecimal maxPrice,
            Integer maxSpice,
            Set<String> excludeAllergens,
            Boolean openOnly,
            Integer limit,
            Double userLat,
            Double userLng,
            String userCity
    ) {
        DishSearchQuery built = buildGlobalDishSearchQuery(
                query, city, cuisine, diet, maxPrice, maxSpice, excludeAllergens, openOnly, limit
        );

        List<GlobalDishRow> rows = jdbcTemplate.query(
                built.sql(),
                (rs, rowNum) -> new GlobalDishRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("external_id"),
                        rs.getString("rest_ext_id"),
                        rs.getString("rest_name"),
                        rs.getString("rest_city"),
                        rs.getBigDecimal("latitude"),
                        rs.getBigDecimal("longitude"),
                        rs.getBigDecimal("distance_km"),
                        rs.getInt("base_prep_minutes"),
                        rs.getString("name"),
                        rs.getString("diet_type"),
                        rs.getBoolean("jain_friendly"),
                        (Integer) rs.getObject("spice_level"),
                        rs.getBigDecimal("price"),
                        (Integer) rs.getObject("prep_minutes"),
                        rs.getBigDecimal("rating"),
                        rs.getBoolean("ingredients_verified"),
                        rs.getBoolean("is_available")
                ),
                built.args().toArray()
        );

        Map<UUID, List<String>> allergensByDish = loadAllergens(
                rows.stream().map(GlobalDishRow::dbId).toList()
        );

        String effectiveUserCity = (userCity != null && !userCity.isBlank()) ? userCity : city;
        List<MenuItemDto> result = new ArrayList<>(rows.size());
        for (GlobalDishRow row : rows) {
            List<String> dishAllergens = allergensByDish.getOrDefault(row.dbId(), List.of());
            int prep = row.prepMinutes() != null ? row.prepMinutes() : row.basePrepMinutes();
            int etaMinutes = etaCalculator.estimate(
                    prep, row.lat(), row.lng(), row.restCity(),
                    row.fallbackDist(), userLat, userLng, effectiveUserCity
            ).estimatedMinutes();

            result.add(new MenuItemDto(
                    row.externalId(),
                    row.dbId(),
                    row.restExternalId(),
                    row.restName(),
                    row.name(),
                    row.dietType(),
                    row.jainFriendly(),
                    row.spiceLevel(),
                    row.price(),
                    prep,
                    row.rating(),
                    dishAllergens,
                    row.ingredientsVerified(),
                    row.isAvailable(),
                    etaMinutes
            ));
        }
        return result;
    }

    public static List<String> tokenizeQuery(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String[] rawParts = query.trim().toLowerCase(Locale.ROOT).split("[^a-z0-9]+");
        List<String> tokens = new ArrayList<>();
        for (String part : rawParts) {
            if (!part.isBlank() && !tokens.contains(part)) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    public static int restaurantMatchScore(RestaurantDto r, String lowerQuery, List<String> tokens) {
        String name = r.name() != null ? r.name().toLowerCase(Locale.ROOT) : "";
        if (name.equals(lowerQuery)) {
            return 0;
        }
        if (name.startsWith(lowerQuery)) {
            return 1;
        }
        if (name.contains(lowerQuery)) {
            return 2;
        }
        if (!tokens.isEmpty() && tokens.stream().allMatch(name::contains)) {
            return 3;
        }
        String cuisine = r.cuisine() != null ? r.cuisine().toLowerCase(Locale.ROOT) : "";
        if (cuisine.contains(lowerQuery) || (!tokens.isEmpty() && tokens.stream().allMatch(cuisine::contains))) {
            return 4;
        }
        return 5;
    }

    public List<String> getCities() {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT city FROM restaurants WHERE city IS NOT NULL ORDER BY city",
                String.class
        );
    }

    public List<String> getCuisines() {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT cuisine FROM restaurants WHERE cuisine IS NOT NULL ORDER BY cuisine",
                String.class
        );
    }

    public Map<UUID, List<String>> loadAllergens(List<UUID> dishIds) {
        Map<UUID, List<String>> map = new HashMap<>();
        if (dishIds == null || dishIds.isEmpty()) {
            return map;
        }
        String placeholders = dishIds.stream().map(id -> "?").collect(Collectors.joining(","));
        String sql = "SELECT menu_item_id, allergen FROM menu_item_allergens "
                + "WHERE menu_item_id IN (" + placeholders + ") ORDER BY allergen";

        jdbcTemplate.query(sql, rs -> {
            UUID dishId = rs.getObject("menu_item_id", UUID.class);
            String allergen = rs.getString("allergen");
            map.computeIfAbsent(dishId, k -> new ArrayList<>()).add(allergen);
        }, dishIds.toArray());

        map.values().forEach(list -> list.sort(Comparator.naturalOrder()));
        return map;
    }

    public static UUID tryParseUuid(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private record GlobalDishRow(
            UUID dbId,
            String externalId,
            String restExternalId,
            String restName,
            String restCity,
            BigDecimal lat,
            BigDecimal lng,
            BigDecimal fallbackDist,
            int basePrepMinutes,
            String name,
            String dietType,
            boolean jainFriendly,
            Integer spiceLevel,
            BigDecimal price,
            Integer prepMinutes,
            BigDecimal rating,
            boolean ingredientsVerified,
            boolean isAvailable
    ) {}

    private record MenuItemRow(
            UUID dbId,
            String externalId,
            String name,
            String dietType,
            boolean jainFriendly,
            Integer spiceLevel,
            BigDecimal price,
            Integer prepMinutes,
            BigDecimal rating,
            boolean ingredientsVerified,
            boolean isAvailable
    ) {}
}
