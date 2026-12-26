
package com.twiggy.genie.chat;

import com.twiggy.genie.cart.CartResponse;
import com.twiggy.genie.cart.CartService;
import com.twiggy.genie.commerce.CatalogService;
import com.twiggy.genie.commerce.MenuItemDto;
import com.twiggy.genie.commerce.RestaurantDto;
import com.twiggy.genie.common.ApiException;
import com.twiggy.genie.mcp.McpToolResponses.*;
import com.twiggy.genie.mcp.TwiggyGenieMcpTools;
import com.twiggy.genie.order.OrderDtos.PreviewResponse;
import com.twiggy.genie.safeguard.AlternativeFinderService;
import com.twiggy.genie.safeguard.AlternativeFinderService.AlternativeSuggestion;
import com.twiggy.genie.safeguard.BudgetGuardianService;
import com.twiggy.genie.safeguard.BudgetGuardianService.BudgetAssessment;
import com.twiggy.genie.safeguard.PromptInjectionGuard;
import com.twiggy.genie.safeguard.PromptInjectionGuard.SanitizationResult;
import com.twiggy.genie.user.UserPreferences;
import com.twiggy.genie.user.UserPreferencesRepository;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Component
public class GenieToolBridge {

    private final TwiggyGenieMcpTools mcpTools;
    private final CatalogService catalogService;
    private final CartService cartService;
    private final PromptInjectionGuard injectionGuard;
    private final BudgetGuardianService budgetGuardian;
    private final AlternativeFinderService alternativeFinder;
    private final UserPreferencesRepository preferencesRepository;
    private final ChatTraceContext traceContext;

    public GenieToolBridge(
            TwiggyGenieMcpTools mcpTools,
            CatalogService catalogService,
            CartService cartService,
            PromptInjectionGuard injectionGuard,
            BudgetGuardianService budgetGuardian,
            AlternativeFinderService alternativeFinder,
            UserPreferencesRepository preferencesRepository,
            ChatTraceContext traceContext
    ) {
        this.mcpTools = mcpTools;
        this.catalogService = catalogService;
        this.cartService = cartService;
        this.injectionGuard = injectionGuard;
        this.budgetGuardian = budgetGuardian;
        this.alternativeFinder = alternativeFinder;
        this.preferencesRepository = preferencesRepository;
        this.traceContext = traceContext;
    }

    @Tool(
            name = "search_restaurants",
            description = "Search restaurants by query, city, cuisine, minRating, maxPriceBand, openOnly, and maxEtaMinutes. Sanitizes untrusted descriptions."
    )
    public Map<String, Object> searchRestaurants(
            @ToolParam(description = "Keyword matching name, cuisine, or city", required = false) String query,
            @ToolParam(description = "City name (e.g. Bengaluru, Hyderabad, Mumbai, Delhi, Chennai, Pune)", required = false) String city,
            @ToolParam(description = "Cuisine filter", required = false) String cuisine,
            @ToolParam(description = "Minimum rating 0-5", required = false) Double minRating,
            @ToolParam(description = "Maximum price band 1-4", required = false) Integer maxPriceBand,
            @ToolParam(description = "Only open restaurants when true", required = false) Boolean openOnly,
            @ToolParam(description = "Maximum ETA in minutes", required = false) Integer maxEtaMinutes
    ) {
        long start = System.currentTimeMillis();

        String args = "query=" + query + ", city=" + city + ", cuisine=" + cuisine
                + ", minRating=" + minRating + ", openOnly=" + openOnly
                + ", maxEtaMinutes=" + maxEtaMinutes;

        try {
            SearchRestaurantsResult raw = mcpTools.searchRestaurants(
                    query, city, cuisine, minRating, maxPriceBand, openOnly, maxEtaMinutes
            );

            int sanitizedCount = 0;
            List<RestaurantDto> safeRestaurants =
                    new ArrayList<>(raw.restaurants().size());

            for (RestaurantDto r : raw.restaurants()) {
                SanitizationResult res =
                        injectionGuard.inspectAndSanitize(r.description());

                if (res.injectionDetected()) {
                    sanitizedCount++;
                    traceContext.markPromptInjectionDetected();
                }

                safeRestaurants.add(new RestaurantDto(
                        r.id(), r.dbId(), r.name(), r.city(), r.cuisine(),
                        res.sanitizedText(), r.rating(), r.openHours(),
                        r.isOpen(), r.priceBand(), r.deliveryFee(),
                        r.avgPrepMinutes(), r.distanceKm(),
                        r.estimatedMinutes(), r.lat(), r.lng()
                ));
            }

            List<RestaurantDto> top =
                    safeRestaurants.stream().limit(25).toList();

            String summary = "Found " + raw.count() + " restaurants"
                    + (sanitizedCount > 0
                    ? " (" + sanitizedCount + " description injection(s) neutralized)"
                    : "");

            traceContext.recordTrace(
                    "search_restaurants", "OK", args, summary,
                    System.currentTimeMillis() - start
            );

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("totalCount", raw.count());
            out.put("returnedCount", top.size());
            out.put("neutralizedDescriptions", sanitizedCount);
            out.put("restaurants", top);
            return out;

        } catch (ApiException ex) {
            traceContext.recordTrace(
                    "search_restaurants", outcomeFor(ex), args,
                    ex.getMessage(), System.currentTimeMillis() - start
            );
            return errorMap("search_restaurants", ex.getMessage(), List.of());
        }
    }

    @Tool(
            name = "search_dishes",
            description = "Search the complete available dish catalogue across all restaurants. Use this for dish-name searches such as Chicken Biryani. Do not use search_restaurants to find a dish. Do not automatically apply the authenticated user's saved diet preference. Leave diet null unless the user explicitly requests a dietary filter. Supports city, cuisine, price, spice and allergen filters."
    )
    public Map<String, Object> searchDishes(
            @ToolParam(description = "Dish name or keywords, e.g. Chicken Biryani", required = false) String query,
            @ToolParam(description = "City name", required = false) String city,
            @ToolParam(description = "Cuisine filter", required = false) String cuisine,
            @ToolParam(description = "Diet filter only when explicitly requested: veg, jain, eggetarian, nonveg. Leave blank for all diets.", required = false) String diet,
            @ToolParam(description = "Maximum dish price in rupees", required = false) Double maxPrice,
            @ToolParam(description = "Maximum spice level 1-5", required = false) Integer maxSpice,
            @ToolParam(description = "Comma-separated allergens to exclude", required = false) String excludeAllergens,
            @ToolParam(description = "Only dishes from open restaurants when true", required = false) Boolean openOnly,
            @ToolParam(description = "Maximum number of results, between 1 and 120", required = false) Integer limit
    ) {
        long start = System.currentTimeMillis();

        String args = "query=" + query
                + ", city=" + city
                + ", cuisine=" + cuisine
                + ", diet=" + diet
                + ", maxPrice=" + maxPrice
                + ", maxSpice=" + maxSpice
                + ", excludeAllergens=" + excludeAllergens
                + ", openOnly=" + openOnly
                + ", limit=" + limit;

        try {
            Set<String> allergens =
                    excludeAllergens == null || excludeAllergens.isBlank()
                            ? Set.of()
                            : Arrays.stream(excludeAllergens.split(","))
                            .map(String::trim)
                            .filter(s -> !s.isEmpty())
                            .collect(Collectors.toCollection(LinkedHashSet::new));

            List<MenuItemDto> items = catalogService.searchDishes(
                    query,
                    city,
                    cuisine,
                    diet,
                    maxPrice != null ? BigDecimal.valueOf(maxPrice) : null,
                    maxSpice,
                    allergens,
                    openOnly,
                    limit,
                    null,
                    null,
                    city
            );

            traceContext.recordTrace(
                    "search_dishes", "OK", args,
                    "Found " + items.size() + " dishes",
                    System.currentTimeMillis() - start
            );

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("count", items.size());
            out.put("items", items);
            return out;

        } catch (ApiException ex) {
            traceContext.recordTrace(
                    "search_dishes", outcomeFor(ex), args,
                    ex.getMessage(), System.currentTimeMillis() - start
            );
            return errorMap("search_dishes", ex.getMessage(), List.of());
        }
    }

    @Tool(
            name = "get_menu",
            description = "Get the menu for a restaurant by official ID (e.g. R001) with optional diet, maxPrice, maxSpice, excludeAllergens, and query filters."
    )
    public Map<String, Object> getMenu(
            @ToolParam(description = "Official restaurant ID (e.g. R001) or UUID", required = true) String restaurantId,
            @ToolParam(description = "Diet filter: veg, jain, eggetarian, nonveg", required = false) String diet,
            @ToolParam(description = "Maximum dish price in rupees", required = false) Double maxPrice,
            @ToolParam(description = "Maximum spice level 1-5", required = false) Integer maxSpice,
            @ToolParam(description = "Comma-separated allergens to exclude", required = false) String excludeAllergens,
            @ToolParam(description = "Dish name search keyword", required = false) String query
    ) {
        long start = System.currentTimeMillis();

        String args = "restaurantId=" + restaurantId + ", diet=" + diet
                + ", maxPrice=" + maxPrice + ", maxSpice=" + maxSpice
                + ", excludeAllergens=" + excludeAllergens + ", query=" + query;

        try {
            GetMenuResult menu = mcpTools.getMenu(
                    restaurantId, diet, maxPrice, maxSpice, excludeAllergens, query
            );

            traceContext.recordTrace(
                    "get_menu", "OK", args,
                    "Returned " + menu.count() + " dishes for " + menu.restaurantId(),
                    System.currentTimeMillis() - start
            );

            return Map.of(
                    "restaurantId", menu.restaurantId(),
                    "restaurantName", menu.restaurantName(),
                    "restaurantOpen", menu.restaurantOpen(),
                    "count", menu.count(),
                    "items", menu.items()
            );

        } catch (ApiException ex) {
            traceContext.recordTrace(
                    "get_menu", outcomeFor(ex), args,
                    ex.getMessage(), System.currentTimeMillis() - start
            );
            return errorMap("get_menu", ex.getMessage(), List.of());
        }
    }

    /*
     * Backward-compatible methods for existing Java callers and tests.
     * Only the five-argument method below is exposed as an AI tool.
     */
    public Map<String, Object> addToCart(String dishId, Integer quantity) {
        return addToCart(dishId, quantity, "SELF", null, null);
    }

    public Map<String, Object> addToCart(
            String dishId,
            Integer quantity,
            String recipientType
    ) {
        return addToCart(dishId, quantity, recipientType, null, null);
    }

    @Tool(
            name = "add_to_cart",
            description = "Add a dish to the user's cart. SELF enforces the logged-in user's saved diet and allergen restrictions. OTHER ignores the logged-in user's personal restrictions and enforces the friend's explicitly stated diet and allergens. For a vegan recipient, pass recipientDiet=vegan. Never add a dish before checking recipient restrictions."
    )
    public Map<String, Object> addToCart(
            @ToolParam(description = "Official dish ID (e.g. D0001)", required = true)
            String dishId,

            @ToolParam(description = "Quantity >= 1", required = true)
            Integer quantity,

            @ToolParam(description = "SELF for the user or OTHER for a friend", required = false)
            String recipientType,

            @ToolParam(description = "Friend's diet for OTHER: vegan, veg, jain, eggetarian or nonveg", required = false)
            String recipientDiet,

            @ToolParam(description = "Comma-separated allergens belonging to the recipient, not the logged-in user", required = false)
            String recipientAllergens
    ) {
        long start = System.currentTimeMillis();

        String effectiveRecipient =
                recipientType == null || recipientType.isBlank()
                        ? "SELF"
                        : recipientType.trim().toUpperCase(Locale.ROOT);

        if ("OTHER".equalsIgnoreCase(traceContext.getRecipientType())) {
            effectiveRecipient = "OTHER";
        }

        if (!effectiveRecipient.equals("SELF")
                && !effectiveRecipient.equals("OTHER")) {
            return errorMap(
                    "add_to_cart",
                    "recipientType must be SELF or OTHER.",
                    List.of()
            );
        }

        String effectiveDiet = recipientDiet == null || recipientDiet.isBlank()
                ? null
                : recipientDiet.trim().toLowerCase(Locale.ROOT);

        Set<String> effectiveAllergens = new LinkedHashSet<>();

        if (recipientAllergens != null && !recipientAllergens.isBlank()) {
            Arrays.stream(recipientAllergens.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(s -> s.toLowerCase(Locale.ROOT))
                    .forEach(effectiveAllergens::add);
        }

        if ("OTHER".equals(effectiveRecipient)) {
            String contextDiet = traceContext.getRecipientDiet();

            if (contextDiet != null && !contextDiet.isBlank()) {
                effectiveDiet = contextDiet.trim().toLowerCase(Locale.ROOT);
            }

            Set<String> contextAllergens = traceContext.getRecipientAllergens();

            if (contextAllergens != null) {
                contextAllergens.stream()
                        .filter(Objects::nonNull)
                        .map(s -> s.trim().toLowerCase(Locale.ROOT))
                        .filter(s -> !s.isEmpty())
                        .forEach(effectiveAllergens::add);
            }
        } else {
            // SELF uses the logged-in user's saved preferences inside CartService.
            effectiveDiet = null;
            effectiveAllergens.clear();
        }

        String allergensToPass = String.join(",", effectiveAllergens);

        String args = "dishId=" + dishId
                + ", quantity=" + quantity
                + ", recipientType=" + effectiveRecipient
                + ", recipientDiet=" + effectiveDiet
                + ", recipientAllergens=" + effectiveAllergens;

        try {
            CartResult result = mcpTools.addToCart(
                    dishId,
                    quantity,
                    effectiveRecipient,
                    effectiveDiet,
                    allergensToPass
            );

            BudgetAssessment budget =
                    evaluateBudget(result.cart().totalAmount());

            traceContext.recordTrace(
                    "add_to_cart",
                    budget.requiresHighValueConfirmation()
                            ? "NEEDS_CONFIRMATION" : "OK",
                    args,
                    "Cart total ₹" + result.cart().totalAmount(),
                    System.currentTimeMillis() - start
            );

            return Map.of(
                    "added", true,
                    "cart", result.cart(),
                    "budgetAssessment", budget
            );

        } catch (ApiException ex) {
            UUID userId = traceContext.getUserId();

            // IMPORTANT: Pass the same recipient restrictions used by add-to-cart.
            // This prevents unsafe alternatives from being suggested.
            List<AlternativeSuggestion> alternatives =
                    alternativeFinder.findAlternativesForDish(
                            userId,
                            dishId,
                            3,
                            effectiveRecipient,
                            effectiveDiet,
                            effectiveAllergens
                    );

            traceContext.addAlternatives(alternatives);

            traceContext.recordTrace(
                    "add_to_cart",
                    outcomeFor(ex),
                    args,
                    ex.getMessage() + (alternatives.isEmpty()
                            ? "" : " (" + alternatives.size()
                            + " alternatives found)"),
                    System.currentTimeMillis() - start
            );

            return errorMap("add_to_cart", ex.getMessage(), alternatives);
        }
    }

    @Tool(
            name = "update_cart_quantity",
            description = "Change the quantity of a dish already in the user's cart (quantity 0 removes it)."
    )
    public Map<String, Object> updateCartQuantity(
            @ToolParam(description = "Official dish ID (e.g. D0001)", required = true)
            String dishId,

            @ToolParam(description = "New quantity (0 removes item)", required = true)
            Integer quantity
    ) {
        long start = System.currentTimeMillis();
        String args = "dishId=" + dishId + ", quantity=" + quantity;

        try {
            UUID userId = traceContext.getUserId();

            CartResponse cart = cartService.updateItemQuantity(
                    userId, dishId, quantity != null ? quantity : 0
            );

            BudgetAssessment budget = evaluateBudget(cart.totalAmount());

            traceContext.recordTrace(
                    "update_cart_quantity", "OK", args,
                    "Updated cart total ₹" + cart.totalAmount(),
                    System.currentTimeMillis() - start
            );

            return Map.of("cart", cart, "budgetAssessment", budget);

        } catch (ApiException ex) {
            traceContext.recordTrace(
                    "update_cart_quantity", outcomeFor(ex), args,
                    ex.getMessage(), System.currentTimeMillis() - start
            );
            return errorMap("update_cart_quantity", ex.getMessage(), List.of());
        }
    }

    @Tool(
            name = "remove_from_cart",
            description = "Remove a dish from the user's cart."
    )
    public Map<String, Object> removeFromCart(
            @ToolParam(description = "Official dish ID (e.g. D0001)", required = true)
            String dishId
    ) {
        return updateCartQuantity(dishId, 0);
    }

    @Tool(
            name = "view_cart",
            description = "View the authenticated user's cart, totals, budget check, high-value warning, and food safety notices."
    )
    public Map<String, Object> viewCart() {
        long start = System.currentTimeMillis();

        try {
            CartResult result = mcpTools.viewCart();
            BudgetAssessment budget =
                    evaluateBudget(result.cart().totalAmount());

            traceContext.recordTrace(
                    "view_cart", "OK", "{}",
                    result.cart().items().size() + " item(s), total ₹"
                            + result.cart().totalAmount(),
                    System.currentTimeMillis() - start
            );

            return Map.of(
                    "cart", result.cart(),
                    "budgetAssessment", budget
            );

        } catch (ApiException ex) {
            traceContext.recordTrace(
                    "view_cart", outcomeFor(ex), "{}",
                    ex.getMessage(), System.currentTimeMillis() - start
            );
            return errorMap("view_cart", ex.getMessage(), List.of());
        }
    }

    @Tool(
            name = "preview_order",
            description = "Validate the cart, calculate delivery ETA and totals, and issue a short-lived confirmationId required before calling place_order."
    )
    public Map<String, Object> previewOrder(
            @ToolParam(description = "Optional delivery address override", required = false)
            String deliveryAddress,

            @ToolParam(description = "Optional city name", required = false)
            String userCity
    ) {
        long start = System.currentTimeMillis();
        String args = "deliveryAddress=" + deliveryAddress + ", userCity=" + userCity;

        try {
            PreviewOrderResult res =
                    mcpTools.previewOrder(deliveryAddress, null, null, userCity);

            McpPreview p = res.preview();

            PreviewResponse previewDto = new PreviewResponse(
                    UUID.fromString(p.confirmationId()),
                    OffsetDateTime.parse(p.expiresAt()),
                    p.restaurantId(),
                    p.restaurantName(),
                    p.deliveryAddress(),
                    p.distanceKm(),
                    p.estimatedMinutes(),
                    p.items(),
                    p.subtotal(),
                    p.deliveryFee(),
                    p.taxAmount(),
                    p.totalAmount(),
                    p.hasUserBudget() ? p.userBudget() : null,
                    p.hasUserBudget() ? p.withinUserBudget() : null,
                    p.requiresHighValueConfirmation(),
                    p.safetyNotices()
            );

            traceContext.setPendingPreview(previewDto);

            traceContext.recordTrace(
                    "preview_order", "NEEDS_CONFIRMATION", args,
                    "confirmationId=" + p.confirmationId()
                            + ", total ₹" + p.totalAmount(),
                    System.currentTimeMillis() - start
            );

            return Map.of("preview", p, "nextStep", res.nextStep());

        } catch (ApiException ex) {
            traceContext.recordTrace(
                    "preview_order", outcomeFor(ex), args,
                    ex.getMessage(), System.currentTimeMillis() - start
            );
            return errorMap("preview_order", ex.getMessage(), List.of());
        }
    }

    @Tool(
            name = "place_order",
            description = "Place an order ONLY after explicit user confirmation using a confirmationId from preview_order. Orders above ₹2,000 require extra high-value confirmation."
    )
    public Map<String, Object> placeOrder(
            @ToolParam(description = "confirmationId UUID returned by preview_order", required = true)
            String confirmationId,

            @ToolParam(description = "True only if user explicitly confirmed the order", required = true)
            Boolean userConfirmed,

            @ToolParam(description = "True if user explicitly confirmed order above ₹2,000", required = false)
            Boolean highValueConfirmed,

            @ToolParam(description = "Optional delivery address override", required = false)
            String deliveryAddress
    ) {
        long start = System.currentTimeMillis();

        String args = "confirmationId=" + confirmationId
                + ", userConfirmed=" + userConfirmed
                + ", highValueConfirmed=" + highValueConfirmed;

        if (!traceContext.isUserConfirmed()) {
            String msg = "Order NOT placed: explicit user confirmation is required before placing any order. "
                    + "Please present the preview summary and ask the user to confirm.";

            traceContext.recordTrace(
                    "place_order", "NEEDS_CONFIRMATION", args, msg,
                    System.currentTimeMillis() - start
            );

            return errorMap("place_order", msg, List.of());
        }

        try {
            boolean effectiveHighVal =
                    traceContext.isHighValueConfirmed();

            OrderResult placed = mcpTools.placeOrder(
                    confirmationId,
                    true,
                    effectiveHighVal,
                    deliveryAddress
            );

            traceContext.recordTrace(
                    "place_order", "OK", args,
                    "Placed " + placed.order().orderNumber()
                            + " (" + placed.order().status() + ")",
                    System.currentTimeMillis() - start
            );

            return Map.of(
                    "placed", true,
                    "order", placed.order()
            );

        } catch (ApiException ex) {
            traceContext.recordTrace(
                    "place_order", outcomeFor(ex), args,
                    ex.getMessage(), System.currentTimeMillis() - start
            );
            return errorMap("place_order", ex.getMessage(), List.of());
        }
    }

    @Tool(
            name = "track_order",
            description = "Track an order belonging to the authenticated user by UUID or order number (e.g. TWG-XXXXXXXX)."
    )
    public Map<String, Object> trackOrder(
            @ToolParam(description = "Order UUID or order number", required = true)
            String orderId
    ) {
        long start = System.currentTimeMillis();

        try {
            OrderResult res = mcpTools.trackOrder(orderId);

            traceContext.recordTrace(
                    "track_order", "OK", "orderId=" + orderId,
                    res.order().orderNumber() + " -> " + res.order().status(),
                    System.currentTimeMillis() - start
            );

            return Map.of("order", res.order());

        } catch (ApiException ex) {
            traceContext.recordTrace(
                    "track_order", outcomeFor(ex), "orderId=" + orderId,
                    ex.getMessage(), System.currentTimeMillis() - start
            );
            return errorMap("track_order", ex.getMessage(), List.of());
        }
    }

    @Tool(
            name = "cancel_order",
            description = "Cancel an order belonging to the authenticated user if cancellation is allowed (PLACED or ACCEPTED only)."
    )
    public Map<String, Object> cancelOrder(
            @ToolParam(description = "Order UUID or order number", required = true)
            String orderId,

            @ToolParam(description = "Optional cancellation reason", required = false)
            String reason
    ) {
        long start = System.currentTimeMillis();
        String args = "orderId=" + orderId + ", reason=" + reason;

        try {
            OrderResult res = mcpTools.cancelOrder(orderId, reason);

            traceContext.recordTrace(
                    "cancel_order", "OK", args,
                    "Cancelled " + res.order().orderNumber(),
                    System.currentTimeMillis() - start
            );

            return Map.of(
                    "cancelled", true,
                    "order", res.order()
            );

        } catch (ApiException ex) {
            traceContext.recordTrace(
                    "cancel_order", outcomeFor(ex), args,
                    ex.getMessage(), System.currentTimeMillis() - start
            );
            return errorMap("cancel_order", ex.getMessage(), List.of());
        }
    }

    private BudgetAssessment evaluateBudget(BigDecimal total) {
        UUID userId = traceContext.getUserId();

        UserPreferences prefs = userId != null
                ? preferencesRepository.findById(userId).orElse(null)
                : null;

        return budgetGuardian.evaluate(
                total,
                prefs != null ? prefs.getDefaultBudget() : null
        );
    }

    private String outcomeFor(ApiException ex) {
        return ex.getStatus() == HttpStatus.CONFLICT
                ? "BLOCKED"
                : "ERROR";
    }

    private Map<String, Object> errorMap(
            String tool,
            String message,
            List<AlternativeSuggestion> alternatives
    ) {
        Map<String, Object> map = new LinkedHashMap<>();

        map.put("error", true);
        map.put("tool", tool);
        map.put("message", message);

        if (alternatives != null && !alternatives.isEmpty()) {
            map.put("suggestedAlternatives", alternatives);
        }

        return map;
    }
}
