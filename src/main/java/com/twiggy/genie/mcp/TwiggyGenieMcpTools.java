
package com.twiggy.genie.mcp;

import com.twiggy.genie.cart.CartResponse;
import com.twiggy.genie.cart.CartService;
import com.twiggy.genie.commerce.CatalogService;
import com.twiggy.genie.commerce.MenuItemDto;
import com.twiggy.genie.commerce.RestaurantDto;
import com.twiggy.genie.common.ApiException;
import com.twiggy.genie.mcp.McpToolResponses.*;
import com.twiggy.genie.order.OrderDtos.OrderView;
import com.twiggy.genie.order.OrderDtos.PlaceRequest;
import com.twiggy.genie.order.OrderDtos.PreviewRequest;
import com.twiggy.genie.order.OrderDtos.PreviewResponse;
import com.twiggy.genie.order.OrderService;
import com.twiggy.genie.user.UserPreferences;
import com.twiggy.genie.user.UserPreferencesRepository;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
public class TwiggyGenieMcpTools {

    private final McpSecurityContext securityContext;
    private final McpToolAuditLogger auditLogger;
    private final CatalogService catalogService;
    private final CartService cartService;
    private final OrderService orderService;
    private final UserPreferencesRepository preferencesRepository;

    public TwiggyGenieMcpTools(
            McpSecurityContext securityContext,
            McpToolAuditLogger auditLogger,
            CatalogService catalogService,
            CartService cartService,
            OrderService orderService,
            UserPreferencesRepository preferencesRepository
    ) {
        this.securityContext = securityContext;
        this.auditLogger = auditLogger;
        this.catalogService = catalogService;
        this.cartService = cartService;
        this.orderService = orderService;
        this.preferencesRepository = preferencesRepository;
    }

    @McpTool(
            name = "search_restaurants",
            description = "Search restaurants by name, city, cuisine, minimum rating, price band, open status, and max ETA.",
            generateOutputSchema = true
    )
    public SearchRestaurantsResult searchRestaurants(
            @McpToolParam(description = "Search keyword", required = false) String query,
            @McpToolParam(description = "City name", required = false) String city,
            @McpToolParam(description = "Cuisine filter", required = false) String cuisine,
            @McpToolParam(description = "Minimum restaurant rating between 0 and 5", required = false) Double minRating,
            @McpToolParam(description = "Maximum price band from 1 to 4", required = false) Integer maxPriceBand,
            @McpToolParam(description = "Only currently open restaurants", required = false) Boolean openOnly,
            @McpToolParam(description = "Maximum ETA in minutes", required = false) Integer maxEtaMinutes
    ) {
        UUID userId = securityContext.currentUserId();

        String args = "query=" + query + ", city=" + city + ", cuisine=" + cuisine
                + ", minRating=" + minRating + ", maxPriceBand=" + maxPriceBand
                + ", openOnly=" + openOnly + ", maxEtaMinutes=" + maxEtaMinutes;

        return runAudited(userId, "search_restaurants", args, () -> {
            UserPreferences prefs = preferencesRepository.findById(userId).orElse(null);
            String userCity = prefs != null ? prefs.getCity() : null;

            String effectiveCity =
                    city != null && !city.isBlank() ? city : null;

            BigDecimal ratingDecimal =
                    minRating != null ? BigDecimal.valueOf(minRating) : null;

            List<RestaurantDto> results = catalogService.searchRestaurants(
                    query, effectiveCity, cuisine, ratingDecimal,
                    maxPriceBand, openOnly, maxEtaMinutes,
                    null, null, userCity
            );

            return SearchRestaurantsResult.of(effectiveCity, results);
        }, res -> "Returned " + res.count() + " restaurants");
    }

    @McpTool(
            name = "get_menu",
            description = "Get dishes for a restaurant with optional diet, price, spice, allergen and dish-name filters.",
            generateOutputSchema = true
    )
    public GetMenuResult getMenu(
            @McpToolParam(description = "Restaurant ID or UUID", required = true) String restaurantId,
            @McpToolParam(description = "Diet filter: veg, jain, eggetarian, nonveg", required = false) String diet,
            @McpToolParam(description = "Maximum dish price", required = false) Double maxPrice,
            @McpToolParam(description = "Maximum spice level from 1 to 5", required = false) Integer maxSpice,
            @McpToolParam(description = "Comma-separated allergens to exclude", required = false) String excludeAllergens,
            @McpToolParam(description = "Dish name search", required = false) String query
    ) {
        UUID userId = securityContext.currentUserId();

        String args = "restaurantId=" + restaurantId + ", diet=" + diet
                + ", maxPrice=" + maxPrice + ", maxSpice=" + maxSpice
                + ", excludeAllergens=" + excludeAllergens + ", query=" + query;

        return runAudited(userId, "get_menu", args, () -> {
            UserPreferences prefs = preferencesRepository.findById(userId).orElse(null);
            String userCity = prefs != null ? prefs.getCity() : null;

            Set<String> excluded = parseCsv(excludeAllergens);

            BigDecimal maxPriceDecimal =
                    maxPrice != null ? BigDecimal.valueOf(maxPrice) : null;

            RestaurantDto restaurant = catalogService.getRestaurant(
                    restaurantId, null, null, userCity
            );

            List<MenuItemDto> items = catalogService.getMenu(
                    restaurantId, diet, maxPriceDecimal, maxSpice,
                    excluded, query, null, null, userCity
            );

            return new GetMenuResult(
                    restaurant.id(),
                    restaurant.name(),
                    restaurant.isOpen(),
                    items.size(),
                    items
            );
        }, res -> "Returned " + res.count() + " dishes for " + res.restaurantId());
    }

    @McpTool(
            name = "add_to_cart",
            description = "Add a dish to the authenticated user's cart. SELF enforces the user's saved diet and allergens. OTHER ignores the user's personal restrictions and enforces the explicitly supplied recipientDiet and recipientAllergens. For a vegan recipient, pass recipientDiet=vegan. Never add an item before checking the recipient's restrictions.",
            generateOutputSchema = true
    )
    public CartResult addToCart(
            @McpToolParam(description = "Official dish ID or UUID", required = true)
            String dishId,

            @McpToolParam(description = "Quantity to add, at least 1", required = true)
            Integer quantity,

            @McpToolParam(description = "SELF for the user or OTHER for a friend. Defaults to SELF.", required = false)
            String recipientType,

            @McpToolParam(description = "Recipient diet for OTHER: vegan, veg, jain, eggetarian or nonveg. Do not use the logged-in user's diet for OTHER.", required = false)
            String recipientDiet,

            @McpToolParam(description = "Comma-separated recipient allergens, for example dairy,peanut,gluten. Pass the friend's restrictions, not the user's saved restrictions.", required = false)
            String recipientAllergens
    ) {
        UUID userId = securityContext.currentUserId();

        int qty = quantity != null ? quantity : 1;

        if (qty < 1) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Quantity must be at least 1"
            );
        }

        String effectiveRecipient =
                recipientType == null || recipientType.isBlank()
                        ? "SELF"
                        : recipientType.trim().toUpperCase(Locale.ROOT);

        if (!effectiveRecipient.equals("SELF")
                && !effectiveRecipient.equals("OTHER")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "recipientType must be SELF or OTHER"
            );
        }

        String effectiveDiet =
                recipientDiet == null || recipientDiet.isBlank()
                        ? null
                        : recipientDiet.trim().toLowerCase(Locale.ROOT);

        Set<String> effectiveAllergens = parseCsv(recipientAllergens);

        if (effectiveRecipient.equals("SELF")) {
            effectiveDiet = null;
            effectiveAllergens = Set.of();
        }

        if (effectiveRecipient.equals("OTHER")
                && effectiveDiet != null
                && !Set.of("vegan", "veg", "jain", "eggetarian", "nonveg")
                .contains(effectiveDiet)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported recipient diet"
            );
        }

        String args = "dishId=" + dishId
                + ", quantity=" + qty
                + ", recipientType=" + effectiveRecipient
                + ", recipientDiet=" + effectiveDiet
                + ", recipientAllergens=" + effectiveAllergens;

        final String dietToPass = effectiveDiet;
        final Set<String> allergensToPass = effectiveAllergens;

        return runAudited(userId, "add_to_cart", args, () -> {

            CartResponse cart = cartService.addItem(
                    userId,
                    dishId,
                    qty,
                    effectiveRecipient,
                    dietToPass,
                    allergensToPass
            );

            return new CartResult(McpCart.from(cart));

        }, res -> "Cart now has " + res.cart().items().size()
                + " line item(s), total ₹" + res.cart().totalAmount());
    }

    @McpTool(
            name = "view_cart",
            description = "View the authenticated user's cart, pricing, budget and food safety notices.",
            generateOutputSchema = true
    )
    public CartResult viewCart() {
        UUID userId = securityContext.currentUserId();

        return runAudited(
                userId,
                "view_cart",
                "{}",
                () -> new CartResult(McpCart.from(cartService.viewCart(userId))),
                res -> "Cart has " + res.cart().items().size()
                        + " line item(s), total ₹" + res.cart().totalAmount()
        );
    }

    @McpTool(
            name = "preview_order",
            description = "Validate the cart, calculate ETA and totals, and issue a confirmationId.",
            generateOutputSchema = true
    )
    public PreviewOrderResult previewOrder(
            @McpToolParam(description = "Optional delivery address", required = false) String deliveryAddress,
            @McpToolParam(description = "Optional latitude", required = false) Double userLat,
            @McpToolParam(description = "Optional longitude", required = false) Double userLng,
            @McpToolParam(description = "Optional city", required = false) String userCity
    ) {
        UUID userId = securityContext.currentUserId();

        String args = "deliveryAddress=" + deliveryAddress + ", userCity=" + userCity;

        return runAudited(userId, "preview_order", args, () -> {
            PreviewResponse preview = orderService.previewOrder(
                    userId,
                    new PreviewRequest(deliveryAddress, userLat, userLng, userCity)
            );

            String nextStep = preview.requiresHighValueConfirmation()
                    ? "Order exceeds ₹2,000. Obtain explicit user and high-value confirmation before placing."
                    : "Present the summary and obtain explicit user confirmation before placing.";

            return new PreviewOrderResult(McpPreview.from(preview), nextStep);
        }, res -> "Preview confirmationId=" + res.preview().confirmationId()
                + ", total ₹" + res.preview().totalAmount());
    }

    @McpTool(
            name = "place_order",
            description = "Place an order using a valid confirmationId after explicit user confirmation.",
            generateOutputSchema = true
    )
    public OrderResult placeOrder(
            @McpToolParam(description = "confirmationId from preview_order", required = true) String confirmationId,
            @McpToolParam(description = "True only after explicit user confirmation", required = true) Boolean userConfirmed,
            @McpToolParam(description = "True only after extra confirmation for orders above ₹2,000", required = false) Boolean highValueConfirmed,
            @McpToolParam(description = "Optional delivery address", required = false) String deliveryAddress
    ) {
        UUID userId = securityContext.currentUserId();

        String args = "confirmationId=" + confirmationId
                + ", userConfirmed=" + userConfirmed
                + ", highValueConfirmed=" + highValueConfirmed;

        return runAudited(userId, "place_order", args, () -> {
            UUID tokenUuid = parseUuidOrThrow(
                    confirmationId,
                    "confirmationId must be a valid UUID from preview_order"
            );

            OrderView order = orderService.placeOrder(
                    userId,
                    new PlaceRequest(
                            tokenUuid,
                            Boolean.TRUE.equals(userConfirmed),
                            highValueConfirmed,
                            deliveryAddress
                    )
            );

            return new OrderResult(McpOrder.from(order));
        }, res -> "Order placed: " + res.order().orderNumber()
                + " (" + res.order().status() + ")");
    }

    @McpTool(
            name = "track_order",
            description = "Track an order belonging to the authenticated user.",
            generateOutputSchema = true
    )
    public OrderResult trackOrder(
            @McpToolParam(description = "Order UUID or order number", required = true)
            String orderId
    ) {
        UUID userId = securityContext.currentUserId();

        return runAudited(
                userId,
                "track_order",
                "orderId=" + orderId,
                () -> new OrderResult(
                        McpOrder.from(orderService.trackOrder(userId, orderId))
                ),
                res -> "Order " + res.order().orderNumber()
                        + " status=" + res.order().status()
        );
    }

    @McpTool(
            name = "cancel_order",
            description = "Cancel an order if cancellation is permitted.",
            generateOutputSchema = true
    )
    public OrderResult cancelOrder(
            @McpToolParam(description = "Order UUID or order number", required = true) String orderId,
            @McpToolParam(description = "Optional cancellation reason", required = false) String reason
    ) {
        UUID userId = securityContext.currentUserId();

        return runAudited(
                userId,
                "cancel_order",
                "orderId=" + orderId + ", reason=" + reason,
                () -> new OrderResult(
                        McpOrder.from(orderService.cancelOrder(userId, orderId, reason))
                ),
                res -> "Order " + res.order().orderNumber() + " cancelled"
        );
    }

    private <T> T runAudited(
            UUID userId,
            String toolName,
            String argsSummary,
            Supplier<T> action,
            Function<T, String> okSummary
    ) {
        long start = System.currentTimeMillis();

        try {
            T result = action.get();

            String outcome = (
                    result instanceof PreviewOrderResult pr
                            && pr.preview().requiresHighValueConfirmation()
            ) ? "NEEDS_CONFIRMATION" : "OK";

            auditLogger.record(
                    userId,
                    toolName,
                    argsSummary,
                    okSummary.apply(result),
                    outcome,
                    System.currentTimeMillis() - start
            );

            return result;

        } catch (ApiException ex) {

            String outcome = ex.getStatus() == HttpStatus.CONFLICT
                    ? "BLOCKED"
                    : "ERROR";

            auditLogger.record(
                    userId,
                    toolName,
                    argsSummary,
                    ex.getMessage(),
                    outcome,
                    System.currentTimeMillis() - start
            );

            throw ex;

        } catch (RuntimeException ex) {

            auditLogger.record(
                    userId,
                    toolName,
                    argsSummary,
                    ex.getMessage(),
                    "ERROR",
                    System.currentTimeMillis() - start
            );

            throw ex;
        }
    }

    private Set<String> parseCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }

        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private UUID parseUuidOrThrow(String raw, String message) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, message);
        }

        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, message);
        }
    }
}
