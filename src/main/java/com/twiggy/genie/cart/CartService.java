
package com.twiggy.genie.cart;

import com.twiggy.genie.commerce.CatalogService;
import com.twiggy.genie.common.ApiException;
import com.twiggy.genie.user.UserPreferences;
import com.twiggy.genie.user.UserPreferencesRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Array;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class CartService {

    private static final BigDecimal TAX_RATE = new BigDecimal("0.05");

    private final JdbcTemplate jdbcTemplate;
    private final CatalogService catalogService;
    private final UserPreferencesRepository preferencesRepository;
    private final CartRulesChecker rulesChecker;
    private final BigDecimal highValueThreshold;

    public CartService(
            JdbcTemplate jdbcTemplate,
            CatalogService catalogService,
            UserPreferencesRepository preferencesRepository,
            CartRulesChecker rulesChecker,
            @Value("${app.order.high-value-threshold:2000}") BigDecimal highValueThreshold
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.catalogService = catalogService;
        this.preferencesRepository = preferencesRepository;
        this.rulesChecker = rulesChecker;
        this.highValueThreshold = highValueThreshold;
    }

    @Transactional
    public CartResponse viewCart(UUID userId) {
        UUID cartId = getOrCreateCartId(userId);
        return buildCartResponse(userId, cartId);
    }

    // Existing calls default to SELF.
    @Transactional
    public CartResponse addItem(
            UUID userId,
            String dishIdOrExternalId,
            int quantity
    ) {
        return addItem(userId, dishIdOrExternalId, quantity, "SELF");
    }

    // Existing calls that specify only recipient type remain supported.
    @Transactional
    public CartResponse addItem(
            UUID userId,
            String dishIdOrExternalId,
            int quantity,
            String recipientTypeRaw
    ) {
        return addItem(
                userId,
                dishIdOrExternalId,
                quantity,
                recipientTypeRaw,
                null,
                Set.of()
        );
    }

    // Recipient-specific restrictions are checked before insertion.
    @Transactional
    public CartResponse addItem(
            UUID userId,
            String dishIdOrExternalId,
            int quantity,
            String recipientTypeRaw,
            String recipientDietRaw,
            Set<String> recipientAllergensRaw
    ) {
        if (quantity < 1) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Quantity must be at least 1"
            );
        }

        String recipientType = recipientTypeRaw == null
                || recipientTypeRaw.isBlank()
                ? "SELF"
                : recipientTypeRaw.trim().toUpperCase(Locale.ROOT);

        if (!recipientType.equals("SELF") && !recipientType.equals("OTHER")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "recipientType must be SELF or OTHER"
            );
        }

        DishLookup dish = lookupDishWithRestaurant(dishIdOrExternalId);

        if (!dish.restaurantOpen()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Restaurant '" + dish.restaurantName() + "' ("
                            + dish.restaurantExternalId()
                            + ") is currently closed and not accepting orders."
            );
        }

        if (!dish.available()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Dish '" + dish.name() + "' (" + dish.externalId()
                            + ") is currently unavailable."
            );
        }

        List<String> dishAllergens = catalogService.loadAllergens(
                List.of(dish.dbId())
        ).getOrDefault(dish.dbId(), List.of());

        UserPreferences prefs = preferencesRepository.findById(userId)
                .orElse(null);

        String userDiet = prefs != null ? prefs.getDietType() : "veg";

        Set<String> userAllergens = prefs != null && prefs.getAllergens() != null
                ? prefs.getAllergens()
                : Set.of();

        String effectiveDiet;
        Set<String> effectiveAllergens;
        boolean enforceDiet;
        boolean enforceAllergens;

        if (recipientType.equals("SELF")) {
            // SELF uses the logged-in user's saved restrictions.
            effectiveDiet = normalizeDiet(userDiet);
            effectiveAllergens = normalizeAllergens(userAllergens);
            enforceDiet = true;
            enforceAllergens = true;
        } else {
            // OTHER uses only restrictions supplied for that recipient.
            // Never inherit the logged-in user's personal restrictions.
            effectiveDiet = normalizeDiet(recipientDietRaw);
            effectiveAllergens = normalizeAllergens(recipientAllergensRaw);

            // Vegan also excludes dairy and eggs.
            if (recipientDietRaw != null
                    && recipientDietRaw.trim().equalsIgnoreCase("vegan")) {
                effectiveAllergens = new LinkedHashSet<>(effectiveAllergens);
                effectiveAllergens.add("dairy");
                effectiveAllergens.add("milk");
                effectiveAllergens.add("egg");
            }

            enforceDiet = effectiveDiet != null;
            enforceAllergens = !effectiveAllergens.isEmpty();
        }

        // Safety check happens BEFORE the database insert.
        rulesChecker.assertDietAndAllergenSafe(
                effectiveDiet,
                effectiveAllergens,
                dish.externalId(),
                dish.name(),
                dish.dietType(),
                dish.jainFriendly(),
                dishAllergens,
                enforceDiet,
                enforceAllergens
        );

        UUID cartId = getOrCreateCartId(userId);

        UUID currentRestDbId = jdbcTemplate.query(
                "SELECT restaurant_id FROM carts WHERE id = ?",
                rs -> rs.next()
                        ? rs.getObject("restaurant_id", UUID.class)
                        : null,
                cartId
        );

        if (currentRestDbId != null
                && !currentRestDbId.equals(dish.restaurantDbId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Your cart already contains items from another restaurant. "
                            + "Clear your cart before adding from '"
                            + dish.restaurantName() + "'."
            );
        }

        if (currentRestDbId == null) {
            jdbcTemplate.update(
                    "UPDATE carts SET restaurant_id = ?, updated_at = NOW() WHERE id = ?",
                    dish.restaurantDbId(),
                    cartId
            );
        } else {
            jdbcTemplate.update(
                    "UPDATE carts SET updated_at = NOW() WHERE id = ?",
                    cartId
            );
        }

        String insertSql = """
                INSERT INTO cart_items
                    (cart_id, menu_item_id, quantity, recipient_type,
                     recipient_diet, recipient_allergens)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (cart_id, menu_item_id, recipient_type)
                DO UPDATE SET
                    quantity = cart_items.quantity + EXCLUDED.quantity,
                    recipient_diet = EXCLUDED.recipient_diet,
                    recipient_allergens = EXCLUDED.recipient_allergens
                """;

        // FIX: Create final copies before using them inside the lambda.
        final Set<String> allergensToSave =
                Set.copyOf(effectiveAllergens);

        final String dietToSave = effectiveDiet;

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(insertSql);

            ps.setObject(1, cartId);
            ps.setObject(2, dish.dbId());
            ps.setInt(3, quantity);
            ps.setString(4, recipientType);
            ps.setString(5, dietToSave);

            Array allergenArray = connection.createArrayOf(
                    "text",
                    allergensToSave.toArray(String[]::new)
            );

            ps.setArray(6, allergenArray);

            return ps;
        });

        return buildCartResponse(userId, cartId);
    }

    private String normalizeDiet(String dietRaw) {
        if (dietRaw == null || dietRaw.isBlank()) {
            return null;
        }

        String diet = dietRaw.trim().toLowerCase(Locale.ROOT);

        if (diet.equals("vegan") || diet.equals("vegetarian")) {
            return "veg";
        }

        if (diet.equals("non-vegetarian")) {
            return "nonveg";
        }

        if (!Set.of("veg", "jain", "eggetarian", "nonveg").contains(diet)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported recipient diet. Use veg, jain, eggetarian, nonveg, or vegan."
            );
        }

        return diet;
    }

    private Set<String> normalizeAllergens(Set<String> allergensRaw) {
        if (allergensRaw == null || allergensRaw.isEmpty()) {
            return new LinkedHashSet<>();
        }

        Set<String> result = new LinkedHashSet<>();

        for (String allergen : allergensRaw) {
            if (allergen != null && !allergen.isBlank()) {
                result.add(allergen.trim().toLowerCase(Locale.ROOT));
            }
        }

        return result;
    }

    @Transactional
    public CartResponse updateItemQuantity(
            UUID userId,
            String dishIdOrExternalId,
            int quantity
    ) {
        if (quantity < 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Quantity must be 0 or greater"
            );
        }

        UUID cartId = getOrCreateCartId(userId);
        DishLookup dish = lookupDishWithRestaurant(dishIdOrExternalId);

        if (quantity == 0) {
            jdbcTemplate.update(
                    "DELETE FROM cart_items WHERE cart_id = ? AND menu_item_id = ?",
                    cartId,
                    dish.dbId()
            );
        } else {
            int updated = jdbcTemplate.update(
                    """
                    UPDATE cart_items
                    SET quantity = ?
                    WHERE cart_id = ? AND menu_item_id = ?
                    """,
                    quantity,
                    cartId,
                    dish.dbId()
            );

            if (updated == 0) {
                throw new ApiException(
                        HttpStatus.NOT_FOUND,
                        "Dish not found in your cart: " + dish.externalId()
                );
            }
        }

        syncRestaurantIfEmpty(cartId);
        return buildCartResponse(userId, cartId);
    }

    @Transactional
    public CartResponse removeItem(
            UUID userId,
            String dishIdOrExternalId
    ) {
        return updateItemQuantity(userId, dishIdOrExternalId, 0);
    }

    @Transactional
    public CartResponse clearCart(UUID userId) {
        UUID cartId = getOrCreateCartId(userId);

        jdbcTemplate.update(
                "DELETE FROM cart_items WHERE cart_id = ?",
                cartId
        );

        jdbcTemplate.update(
                "UPDATE carts SET restaurant_id = NULL, updated_at = NOW() WHERE id = ?",
                cartId
        );

        return buildCartResponse(userId, cartId);
    }

    public UUID getOrCreateCartId(UUID userId) {
        return jdbcTemplate.queryForObject(
                """
                INSERT INTO carts (user_id)
                VALUES (?)
                ON CONFLICT (user_id)
                DO UPDATE SET updated_at = carts.updated_at
                RETURNING id
                """,
                UUID.class,
                userId
        );
    }

    private void syncRestaurantIfEmpty(UUID cartId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cart_items WHERE cart_id = ?",
                Integer.class,
                cartId
        );

        if (count == null || count == 0) {
            jdbcTemplate.update(
                    "UPDATE carts SET restaurant_id = NULL, updated_at = NOW() WHERE id = ?",
                    cartId
            );
        } else {
            jdbcTemplate.update(
                    "UPDATE carts SET updated_at = NOW() WHERE id = ?",
                    cartId
            );
        }
    }

    private CartResponse buildCartResponse(UUID userId, UUID cartId) {
        List<RawCartItem> rawItems = jdbcTemplate.query(
                """
                SELECT m.id AS dish_db_id,
                       m.external_id AS dish_ext_id,
                       m.name AS dish_name,
                       m.diet_type,
                       m.jain_friendly,
                       m.ingredients_verified,
                       m.price,
                       COALESCE(m.prep_minutes, r.base_prep_minutes) AS prep_minutes,
                       ci.quantity,
                       ci.recipient_type,
                       r.id AS rest_db_id,
                       r.external_id AS rest_ext_id,
                       r.name AS rest_name,
                       r.is_open AS rest_open,
                       r.delivery_fee
                FROM cart_items ci
                JOIN menu_items m ON m.id = ci.menu_item_id
                JOIN restaurants r ON r.id = m.restaurant_id
                WHERE ci.cart_id = ?
                ORDER BY ci.added_at ASC, m.external_id ASC, ci.recipient_type ASC
                """,
                (rs, rowNum) -> new RawCartItem(
                        rs.getObject("dish_db_id", UUID.class),
                        rs.getString("dish_ext_id"),
                        rs.getString("dish_name"),
                        rs.getString("diet_type"),
                        rs.getBoolean("jain_friendly"),
                        rs.getBoolean("ingredients_verified"),
                        rs.getBigDecimal("price"),
                        rs.getInt("prep_minutes"),
                        rs.getInt("quantity"),
                        rs.getString("recipient_type"),
                        rs.getObject("rest_db_id", UUID.class),
                        rs.getString("rest_ext_id"),
                        rs.getString("rest_name"),
                        rs.getBoolean("rest_open"),
                        rs.getBigDecimal("delivery_fee")
                ),
                cartId
        );

        UserPreferences prefs = preferencesRepository.findById(userId)
                .orElse(null);

        BigDecimal userBudget = prefs != null
                ? prefs.getDefaultBudget()
                : null;

        if (rawItems.isEmpty()) {
            return new CartResponse(
                    cartId, null, null, null, null, List.of(),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    userBudget,
                    userBudget != null ? Boolean.TRUE : null,
                    false,
                    List.of()
            );
        }

        Map<UUID, List<String>> allergensByDish =
                catalogService.loadAllergens(
                        rawItems.stream()
                                .map(RawCartItem::dishDbId)
                                .distinct()
                                .toList()
                );

        List<CartItemDto> items = new ArrayList<>();
        List<String> safetyNotices = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;

        for (RawCartItem r : rawItems) {
            List<String> allergens = allergensByDish.getOrDefault(
                    r.dishDbId(),
                    List.of()
            );

            BigDecimal lineTotal = r.unitPrice()
                    .multiply(BigDecimal.valueOf(r.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);

            subtotal = subtotal.add(lineTotal);

            items.add(new CartItemDto(
                    r.dishExtId(),
                    r.dishDbId(),
                    r.dishName(),
                    r.dietType(),
                    r.jainFriendly(),
                    allergens,
                    r.ingredientsVerified(),
                    r.unitPrice().setScale(2, RoundingMode.HALF_UP),
                    r.quantity(),
                    lineTotal,
                    r.prepMinutes(),
                    r.recipientType()
            ));

            String notice = rulesChecker.unverifiedIngredientNotice(
                    r.dishName(),
                    r.dishExtId(),
                    r.ingredientsVerified()
            );

            if (notice != null) {
                safetyNotices.add(notice);
            }
        }

        RawCartItem first = rawItems.get(0);

        if (!first.restOpen()) {
            safetyNotices.add(
                    "Warning: Restaurant '" + first.restName()
                            + "' is currently closed."
            );
        }

        BigDecimal deliveryFee = first.deliveryFee()
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal taxAmount = subtotal.multiply(TAX_RATE)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalAmount = subtotal
                .add(deliveryFee)
                .add(taxAmount)
                .setScale(2, RoundingMode.HALF_UP);

        Boolean withinBudget = userBudget != null
                ? totalAmount.compareTo(userBudget) <= 0
                : null;

        boolean requiresHighValueAck =
                totalAmount.compareTo(highValueThreshold) > 0;

        if (requiresHighValueAck) {
            safetyNotices.add(
                    "High-value order: total exceeds ₹" + highValueThreshold
                            + ". Extra confirmation is required before placing this order."
            );
        }

        if (Boolean.FALSE.equals(withinBudget)) {
            safetyNotices.add(
                    "Budget notice: total ₹" + totalAmount
                            + " exceeds your saved budget of ₹" + userBudget + "."
            );
        }

        return new CartResponse(
                cartId,
                first.restExtId(),
                first.restDbId(),
                first.restName(),
                first.restOpen(),
                items,
                subtotal.setScale(2, RoundingMode.HALF_UP),
                deliveryFee,
                taxAmount,
                totalAmount,
                userBudget,
                withinBudget,
                requiresHighValueAck,
                safetyNotices
        );
    }

    private DishLookup lookupDishWithRestaurant(String dishIdOrExternalId) {
        UUID uuid = CatalogService.tryParseUuid(dishIdOrExternalId);

        String sql = uuid != null
                ? """
                  SELECT m.id, m.external_id, m.name, m.diet_type,
                         m.jain_friendly, m.is_available,
                         r.id AS rest_db_id, r.external_id AS rest_ext_id,
                         r.name AS rest_name, r.is_open
                  FROM menu_items m
                  JOIN restaurants r ON r.id = m.restaurant_id
                  WHERE m.id = ?
                  """
                : """
                  SELECT m.id, m.external_id, m.name, m.diet_type,
                         m.jain_friendly, m.is_available,
                         r.id AS rest_db_id, r.external_id AS rest_ext_id,
                         r.name AS rest_name, r.is_open
                  FROM menu_items m
                  JOIN restaurants r ON r.id = m.restaurant_id
                  WHERE UPPER(m.external_id) = UPPER(?)
                  """;

        Object key = uuid != null ? uuid : dishIdOrExternalId.trim();

        List<DishLookup> rows = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new DishLookup(
                        rs.getObject("id", UUID.class),
                        rs.getString("external_id"),
                        rs.getString("name"),
                        rs.getString("diet_type"),
                        rs.getBoolean("jain_friendly"),
                        rs.getBoolean("is_available"),
                        rs.getObject("rest_db_id", UUID.class),
                        rs.getString("rest_ext_id"),
                        rs.getString("rest_name"),
                        rs.getBoolean("is_open")
                ),
                key
        );

        if (rows.isEmpty()) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Dish not found: " + dishIdOrExternalId
            );
        }

        return rows.get(0);
    }

    private record DishLookup(
            UUID dbId,
            String externalId,
            String name,
            String dietType,
            boolean jainFriendly,
            boolean available,
            UUID restaurantDbId,
            String restaurantExternalId,
            String restaurantName,
            boolean restaurantOpen
    ) {}

    private record RawCartItem(
            UUID dishDbId,
            String dishExtId,
            String dishName,
            String dietType,
            boolean jainFriendly,
            boolean ingredientsVerified,
            BigDecimal unitPrice,
            int prepMinutes,
            int quantity,
            String recipientType,
            UUID restDbId,
            String restExtId,
            String restName,
            boolean restOpen,
            BigDecimal deliveryFee
    ) {}
}
