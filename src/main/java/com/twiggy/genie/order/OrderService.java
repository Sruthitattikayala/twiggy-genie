
package com.twiggy.genie.order;

import com.twiggy.genie.cart.CartItemDto;
import com.twiggy.genie.cart.CartResponse;
import com.twiggy.genie.cart.CartRulesChecker;
import com.twiggy.genie.cart.CartService;
import com.twiggy.genie.commerce.CatalogService;
import com.twiggy.genie.commerce.EtaCalculator;
import com.twiggy.genie.commerce.RestaurantDto;
import com.twiggy.genie.common.ApiException;
import com.twiggy.genie.order.OrderDtos.*;
import com.twiggy.genie.user.UserPreferences;
import com.twiggy.genie.user.UserPreferencesRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class OrderService {

    private final JdbcTemplate jdbcTemplate;
    private final CartService cartService;
    private final CatalogService catalogService;
    private final EtaCalculator etaCalculator;
    private final CartRulesChecker rulesChecker;
    private final UserPreferencesRepository preferencesRepository;
    private final long expiryMinutes;

    public OrderService(
            JdbcTemplate jdbcTemplate,
            CartService cartService,
            CatalogService catalogService,
            EtaCalculator etaCalculator,
            CartRulesChecker rulesChecker,
            UserPreferencesRepository preferencesRepository,
            @Value("${app.order.confirmation-expiry-minutes:5}") long expiryMinutes
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.cartService = cartService;
        this.catalogService = catalogService;
        this.etaCalculator = etaCalculator;
        this.rulesChecker = rulesChecker;
        this.preferencesRepository = preferencesRepository;
        this.expiryMinutes = expiryMinutes;
    }

    @Transactional
    public PreviewResponse previewOrder(UUID userId, PreviewRequest request) {

        CartResponse cart = cartService.viewCart(userId);

        if (cart.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Your cart is empty");
        }

        if (!Boolean.TRUE.equals(cart.restaurantOpen())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Restaurant '" + cart.restaurantName() + "' is currently closed"
            );
        }

        UserPreferences prefs = preferencesRepository.findById(userId).orElse(null);

        revalidateCartItems(cart, prefs);

        String address = resolveAddress(
                request != null ? request.deliveryAddress() : null,
                prefs
        );

        String city = request != null && notBlank(request.userCity())
                ? request.userCity().trim()
                : (prefs != null ? prefs.getCity() : null);

        RestaurantDto restaurant = catalogService.getRestaurant(
                cart.restaurantId(),
                request != null ? request.userLat() : null,
                request != null ? request.userLng() : null,
                city
        );

        int maxPrep = cart.items()
                .stream()
                .mapToInt(CartItemDto::prepMinutes)
                .max()
                .orElse(restaurant.avgPrepMinutes());

        EtaCalculator.EtaResult eta = etaCalculator.estimate(
                maxPrep,
                restaurant.lat(),
                restaurant.lng(),
                restaurant.city(),
                BigDecimal.valueOf(restaurant.distanceKm()),
                request != null ? request.userLat() : null,
                request != null ? request.userLng() : null,
                city
        );

        String snapshotHash = computeSnapshotHash(cart);

        OffsetDateTime expiresAt =
                OffsetDateTime.now().plusMinutes(expiryMinutes);

        UUID token = jdbcTemplate.queryForObject("""
                INSERT INTO order_confirmation_tokens (
                    user_id, cart_snapshot_hash, subtotal_amount, delivery_fee,
                    tax_amount, total_amount, requires_high_value_ack,
                    high_value_confirmed, expires_at, used
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, FALSE, ?, FALSE)
                RETURNING token
                """,
                UUID.class,
                userId,
                snapshotHash,
                cart.subtotal(),
                cart.deliveryFee(),
                cart.taxAmount(),
                cart.totalAmount(),
                cart.requiresHighValueConfirmation(),
                expiresAt
        );

        List<LineItem> lines = cart.items()
                .stream()
                .map(i -> new LineItem(
                        i.dishId(),
                        i.name(),
                        i.unitPrice(),
                        i.quantity(),
                        i.lineTotal(),
                        i.dietType(),
                        i.allergens(),
                        i.recipientType()
                ))
                .toList();

        return new PreviewResponse(
                token,
                expiresAt,
                cart.restaurantId(),
                cart.restaurantName(),
                address,
                eta.distanceKm(),
                eta.estimatedMinutes(),
                lines,
                cart.subtotal(),
                cart.deliveryFee(),
                cart.taxAmount(),
                cart.totalAmount(),
                cart.userBudget(),
                cart.withinUserBudget(),
                cart.requiresHighValueConfirmation(),
                cart.safetyNotices()
        );
    }

    @Transactional
    public OrderView placeOrder(UUID userId, PlaceRequest request) {

        if (request == null || request.confirmationId() == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "confirmationId from preview_order is required"
            );
        }

        if (!request.userConfirmed()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Explicit user confirmation is required before placing an order"
            );
        }

        TokenRow token = loadTokenForUser(userId, request.confirmationId());

        if (token.used()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Confirmation token has already been used"
            );
        }

        if (!token.expiresAt().isAfter(OffsetDateTime.now())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Confirmation token has expired. Please preview the order again."
            );
        }

        boolean highValueConfirmed =
                Boolean.TRUE.equals(request.highValueConfirmed());

        if (token.requiresHighValueAck() && !highValueConfirmed) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Order total exceeds high-value threshold (₹"
                            + token.totalAmount()
                            + "). Explicit high-value confirmation is required."
            );
        }

        CartResponse cart = cartService.viewCart(userId);

        if (cart.items().isEmpty()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Your cart is empty"
            );
        }

        if (!Boolean.TRUE.equals(cart.restaurantOpen())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Restaurant '" + cart.restaurantName() + "' is currently closed"
            );
        }

        UserPreferences prefs = preferencesRepository.findById(userId).orElse(null);

        revalidateCartItems(cart, prefs);

        String currentHash = computeSnapshotHash(cart);

        if (!currentHash.equals(token.cartSnapshotHash())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Your cart changed after preview. Please preview the order again before placing."
            );
        }

        int claimed = jdbcTemplate.update("""
                UPDATE order_confirmation_tokens
                SET used = TRUE, high_value_confirmed = ?
                WHERE token = ? AND user_id = ?
                  AND used = FALSE AND expires_at > NOW()
                """,
                highValueConfirmed,
                token.token(),
                userId
        );

        if (claimed != 1) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Confirmation token is no longer valid"
            );
        }

        String address = resolveAddress(request.deliveryAddress(), prefs);

        if (!notBlank(address)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Delivery address is required to place an order"
            );
        }

        RestaurantDto restaurant = catalogService.getRestaurant(
                cart.restaurantId(),
                null,
                null,
                prefs != null ? prefs.getCity() : null
        );

        int maxPrep = cart.items()
                .stream()
                .mapToInt(CartItemDto::prepMinutes)
                .max()
                .orElse(restaurant.avgPrepMinutes());

        int estimatedMinutes = etaCalculator.estimate(
                maxPrep,
                restaurant.lat(),
                restaurant.lng(),
                restaurant.city(),
                BigDecimal.valueOf(restaurant.distanceKm()),
                null,
                null,
                prefs != null ? prefs.getCity() : null
        ).estimatedMinutes();

        String orderNumber = "TWG-" +
                UUID.randomUUID().toString()
                        .substring(0, 8)
                        .toUpperCase(Locale.ROOT);

        UUID orderId = jdbcTemplate.queryForObject("""
                INSERT INTO orders (
                    order_number, user_id, restaurant_id, confirmation_token,
                    status, delivery_address, estimated_minutes,
                    subtotal_amount, delivery_fee, tax_amount, total_amount
                )
                VALUES (?, ?, ?, ?, 'PLACED', ?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                UUID.class,
                orderNumber,
                userId,
                cart.restaurantDbId(),
                token.token(),
                address,
                estimatedMinutes,
                token.subtotal(),
                token.deliveryFee(),
                token.taxAmount(),
                token.totalAmount()
        );

        for (CartItemDto item : cart.items()) {

            String allergensLabel = item.allergens().isEmpty()
                    ? null
                    : String.join(",", item.allergens());

            jdbcTemplate.update("""
                    INSERT INTO order_items (
                        order_id, menu_item_id, item_name,
                        unit_price, quantity, diet_type,
                        allergens_label, recipient_type
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    orderId,
                    item.dishDbId(),
                    item.name(),
                    item.unitPrice(),
                    item.quantity(),
                    item.dietType(),
                    allergensLabel,
                    item.recipientType()
            );
        }

        appendStatusHistory(
                orderId,
                OrderStatus.PLACED,
                "Order placed after user confirmation"
        );

        cartService.clearCart(userId);

        return getOrderView(userId, orderId);
    }

    @Transactional(readOnly = true)
    public List<OrderView> listOrders(UUID userId) {

        List<UUID> orderIds = jdbcTemplate.queryForList(
                "SELECT id FROM orders WHERE user_id = ? ORDER BY placed_at DESC",
                UUID.class,
                userId
        );

        return orderIds.stream()
                .map(id -> getOrderView(userId, id))
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderView trackOrder(UUID userId, String orderIdOrNumber) {

        UUID orderId = resolveUserOrderId(userId, orderIdOrNumber);

        return getOrderView(userId, orderId);
    }

    @Transactional
    public OrderView cancelOrder(
            UUID userId,
            String orderIdOrNumber,
            String reason
    ) {

        UUID orderId = resolveUserOrderId(userId, orderIdOrNumber);

        String currentRaw = jdbcTemplate.queryForObject(
                "SELECT status FROM orders WHERE id = ? AND user_id = ?",
                String.class,
                orderId,
                userId
        );

        OrderStatus current = OrderStatus.parse(currentRaw);

        if (!current.canCancel()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Order cannot be cancelled while in status " + current.name()
                            + ". Cancellation is only permitted in PLACED or ACCEPTED."
            );
        }

        String safeReason = notBlank(reason)
                ? reason.trim()
                : "Cancelled by customer";

        jdbcTemplate.update("""
                UPDATE orders
                SET status = 'CANCELLED',
                    cancellation_reason = ?,
                    updated_at = NOW()
                WHERE id = ? AND user_id = ?
                """,
                safeReason,
                orderId,
                userId
        );

        appendStatusHistory(
                orderId,
                OrderStatus.CANCELLED,
                safeReason
        );

        return getOrderView(userId, orderId);
    }

    @Transactional
    public OrderView transitionStatus(
            UUID userId,
            String orderIdOrNumber,
            OrderStatus target,
            String note
    ) {

        UUID orderId = resolveUserOrderId(userId, orderIdOrNumber);

        String currentRaw = jdbcTemplate.queryForObject(
                "SELECT status FROM orders WHERE id = ? AND user_id = ?",
                String.class,
                orderId,
                userId
        );

        OrderStatus current = OrderStatus.parse(currentRaw);

        if (!current.canTransitionTo(target)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Invalid order lifecycle transition: "
                            + current.name() + " -> " + target.name()
            );
        }

        jdbcTemplate.update(
                "UPDATE orders SET status = ?, updated_at = NOW() WHERE id = ? AND user_id = ?",
                target.name(),
                orderId,
                userId
        );

        appendStatusHistory(
                orderId,
                target,
                notBlank(note)
                        ? note.trim()
                        : "Status updated to " + target.name()
        );

        return getOrderView(userId, orderId);
    }

    private void revalidateCartItems(
            CartResponse cart,
            UserPreferences prefs
    ) {

        String userDiet = prefs != null
                ? prefs.getDietType()
                : "veg";

        Set<String> userAllergens = prefs != null
                ? prefs.getAllergens()
                : Set.of();

        for (CartItemDto item : cart.items()) {

            Boolean available = jdbcTemplate.query(
                    "SELECT is_available FROM menu_items WHERE id = ?",
                    rs -> rs.next()
                            ? rs.getBoolean("is_available")
                            : Boolean.FALSE,
                    item.dishDbId()
            );

            if (!Boolean.TRUE.equals(available)) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "Dish '" + item.name() + "' (" + item.dishId()
                                + ") is no longer available"
                );
            }

            boolean isSelf =
                    !"OTHER".equalsIgnoreCase(item.recipientType());

            rulesChecker.assertDietAndAllergenSafe(
                    userDiet,
                    userAllergens,
                    item.dishId(),
                    item.name(),
                    item.dietType(),
                    item.jainFriendly(),
                    item.allergens(),
                    isSelf,
                    isSelf
            );
        }
    }

    private TokenRow loadTokenForUser(UUID userId, UUID tokenId) {

        List<TokenRow> rows = jdbcTemplate.query("""
                SELECT token, cart_snapshot_hash, subtotal_amount,
                       delivery_fee, tax_amount, total_amount,
                       requires_high_value_ack, expires_at, used
                FROM order_confirmation_tokens
                WHERE token = ? AND user_id = ?
                """,
                (rs, rowNum) -> new TokenRow(
                        rs.getObject("token", UUID.class),
                        rs.getString("cart_snapshot_hash"),
                        rs.getBigDecimal("subtotal_amount"),
                        rs.getBigDecimal("delivery_fee"),
                        rs.getBigDecimal("tax_amount"),
                        rs.getBigDecimal("total_amount"),
                        rs.getBoolean("requires_high_value_ack"),
                        rs.getObject("expires_at", OffsetDateTime.class),
                        rs.getBoolean("used")
                ),
                tokenId,
                userId
        );

        if (rows.isEmpty()) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Confirmation token not found"
            );
        }

        return rows.get(0);
    }

    private UUID resolveUserOrderId(UUID userId, String idOrNumber) {

        UUID uuid = CatalogService.tryParseUuid(idOrNumber);

        List<UUID> ids = uuid != null
                ? jdbcTemplate.queryForList(
                "SELECT id FROM orders WHERE id = ? AND user_id = ?",
                UUID.class,
                uuid,
                userId
        )
                : jdbcTemplate.queryForList(
                "SELECT id FROM orders WHERE UPPER(order_number) = UPPER(?) AND user_id = ?",
                UUID.class,
                idOrNumber.trim(),
                userId
        );

        if (ids.isEmpty()) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Order not found: " + idOrNumber
            );
        }

        return ids.get(0);
    }

    private OrderView getOrderView(UUID userId, UUID orderId) {

        List<OrderHeader> headers = jdbcTemplate.query("""
                SELECT o.id, o.order_number,
                       r.external_id AS rest_ext_id,
                       r.name AS rest_name,
                       o.status, o.delivery_address,
                       o.estimated_minutes,
                       o.subtotal_amount, o.delivery_fee,
                       o.tax_amount, o.total_amount,
                       o.cancellation_reason,
                       o.placed_at, o.updated_at
                FROM orders o
                JOIN restaurants r ON r.id = o.restaurant_id
                WHERE o.id = ? AND o.user_id = ?
                """,
                (rs, rowNum) -> new OrderHeader(
                        rs.getObject("id", UUID.class),
                        rs.getString("order_number"),
                        rs.getString("rest_ext_id"),
                        rs.getString("rest_name"),
                        rs.getString("status"),
                        rs.getString("delivery_address"),
                        rs.getInt("estimated_minutes"),
                        rs.getBigDecimal("subtotal_amount"),
                        rs.getBigDecimal("delivery_fee"),
                        rs.getBigDecimal("tax_amount"),
                        rs.getBigDecimal("total_amount"),
                        rs.getString("cancellation_reason"),
                        rs.getObject("placed_at", OffsetDateTime.class),
                        rs.getObject("updated_at", OffsetDateTime.class)
                ),
                orderId,
                userId
        );

        if (headers.isEmpty()) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "Order not found"
            );
        }

        OrderHeader h = headers.get(0);

        List<LineItem> items = jdbcTemplate.query("""
                SELECT COALESCE(m.external_id, '') AS dish_ext_id,
                       oi.item_name, oi.unit_price,
                       oi.quantity, oi.diet_type,
                       oi.allergens_label, oi.recipient_type
                FROM order_items oi
                LEFT JOIN menu_items m ON m.id = oi.menu_item_id
                WHERE oi.order_id = ?
                ORDER BY oi.item_name ASC, oi.recipient_type ASC
                """,
                (rs, rowNum) -> {

                    BigDecimal price = rs.getBigDecimal("unit_price");
                    int qty = rs.getInt("quantity");

                    String label = rs.getString("allergens_label");

                    List<String> allergens =
                            label == null || label.isBlank()
                                    ? List.of()
                                    : Arrays.stream(label.split(","))
                                    .map(String::trim)
                                    .filter(s -> !s.isEmpty())
                                    .toList();

                    return new LineItem(
                            rs.getString("dish_ext_id"),
                            rs.getString("item_name"),
                            price,
                            qty,
                            price.multiply(BigDecimal.valueOf(qty)),
                            rs.getString("diet_type"),
                            allergens,
                            rs.getString("recipient_type")
                    );
                },
                orderId
        );

        List<StatusEvent> timeline = jdbcTemplate.query("""
                SELECT status, note, changed_at
                FROM order_status_history
                WHERE order_id = ?
                ORDER BY changed_at ASC, id ASC
                """,
                (rs, rowNum) -> new StatusEvent(
                        rs.getString("status"),
                        rs.getString("note"),
                        rs.getObject("changed_at", OffsetDateTime.class)
                ),
                orderId
        );

        OrderStatus parsed = OrderStatus.parse(h.status());

        return new OrderView(
                h.id(),
                h.orderNumber(),
                h.restExtId(),
                h.restName(),
                h.status(),
                parsed.canCancel(),
                h.deliveryAddress(),
                h.estimatedMinutes(),
                h.subtotal(),
                h.deliveryFee(),
                h.taxAmount(),
                h.totalAmount(),
                h.cancellationReason(),
                h.placedAt(),
                h.updatedAt(),
                items,
                timeline
        );
    }

    private void appendStatusHistory(
            UUID orderId,
            OrderStatus status,
            String note
    ) {

        jdbcTemplate.update(
                "INSERT INTO order_status_history (order_id, status, note) VALUES (?, ?, ?)",
                orderId,
                status.name(),
                note
        );
    }

    private String computeSnapshotHash(CartResponse cart) {

        StringBuilder sb = new StringBuilder();

        sb.append(cart.restaurantId())
                .append("|")
                .append(cart.totalAmount().toPlainString())
                .append("|");

        cart.items().stream()
                .sorted(
                        Comparator.comparing(CartItemDto::dishId)
                                .thenComparing(CartItemDto::recipientType)
                )
                .forEach(i -> sb.append(i.dishId())
                        .append(":")
                        .append(i.recipientType())
                        .append(":")
                        .append(i.quantity())
                        .append(":")
                        .append(i.unitPrice().toPlainString())
                        .append(";"));

        try {

            MessageDigest md = MessageDigest.getInstance("SHA-256");

            byte[] digest = md.digest(
                    sb.toString().getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(digest);

        } catch (NoSuchAlgorithmException ex) {

            throw new IllegalStateException(
                    "SHA-256 not available",
                    ex
            );
        }
    }

    private String resolveAddress(
            String override,
            UserPreferences prefs
    ) {

        if (notBlank(override)) {
            return override.trim();
        }

        if (prefs != null && notBlank(prefs.getDeliveryAddress())) {
            return prefs.getDeliveryAddress().trim();
        }

        return "Default Delivery Address";
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private record TokenRow(
            UUID token,
            String cartSnapshotHash,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            boolean requiresHighValueAck,
            OffsetDateTime expiresAt,
            boolean used
    ) {}

    private record OrderHeader(
            UUID id,
            String orderNumber,
            String restExtId,
            String restName,
            String status,
            String deliveryAddress,
            int estimatedMinutes,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String cancellationReason,
            OffsetDateTime placedAt,
            OffsetDateTime updatedAt
    ) {}
}
