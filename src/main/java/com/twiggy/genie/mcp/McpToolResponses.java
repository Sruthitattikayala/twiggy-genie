package com.twiggy.genie.mcp;

import com.twiggy.genie.cart.CartItemDto;
import com.twiggy.genie.cart.CartResponse;
import com.twiggy.genie.commerce.MenuItemDto;
import com.twiggy.genie.commerce.RestaurantDto;
import com.twiggy.genie.order.OrderDtos.LineItem;
import com.twiggy.genie.order.OrderDtos.OrderView;
import com.twiggy.genie.order.OrderDtos.PreviewResponse;
import com.twiggy.genie.order.OrderDtos.StatusEvent;

import java.math.BigDecimal;
import java.util.List;

/**
 * Typed, null-safe root object wrappers for all 8 MCP tools.
 * Spring AI MCP validates every tool return value against its generated JSON Schema
 * outputSchema, so nullable values are normalized to non-null defaults (e.g. "", 0, false).
 */
public final class McpToolResponses {

    private McpToolResponses() {}

    public record SearchRestaurantsResult(
            int count,
            String cityFilter,
            List<RestaurantDto> restaurants
    ) {
        public static SearchRestaurantsResult of(String cityFilter, List<RestaurantDto> restaurants) {
            return new SearchRestaurantsResult(
                    restaurants.size(),
                    cityFilter != null ? cityFilter : "",
                    restaurants
            );
        }
    }

    public record GetMenuResult(
            String restaurantId,
            String restaurantName,
            boolean restaurantOpen,
            int count,
            List<MenuItemDto> items
    ) {}

    public record McpCart(
            String cartId,
            boolean empty,
            String restaurantId,
            String restaurantDbId,
            String restaurantName,
            boolean restaurantOpen,
            List<CartItemDto> items,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            boolean hasUserBudget,
            BigDecimal userBudget,
            boolean withinUserBudget,
            boolean requiresHighValueConfirmation,
            List<String> safetyNotices
    ) {
        public static McpCart from(CartResponse c) {
            boolean hasBudget = c.userBudget() != null;
            return new McpCart(
                    c.cartId() != null ? c.cartId().toString() : "",
                    c.items().isEmpty(),
                    c.restaurantId() != null ? c.restaurantId() : "",
                    c.restaurantDbId() != null ? c.restaurantDbId().toString() : "",
                    c.restaurantName() != null ? c.restaurantName() : "",
                    Boolean.TRUE.equals(c.restaurantOpen()),
                    c.items(),
                    zeroIfNull(c.subtotal()),
                    zeroIfNull(c.deliveryFee()),
                    zeroIfNull(c.taxAmount()),
                    zeroIfNull(c.totalAmount()),
                    hasBudget,
                    zeroIfNull(c.userBudget()),
                    !hasBudget || Boolean.TRUE.equals(c.withinUserBudget()),
                    c.requiresHighValueConfirmation(),
                    c.safetyNotices() != null ? c.safetyNotices() : List.of()
            );
        }
    }

    public record CartResult(McpCart cart) {}

    public record McpPreview(
            String confirmationId,
            String expiresAt,
            String restaurantId,
            String restaurantName,
            String deliveryAddress,
            double distanceKm,
            int estimatedMinutes,
            List<LineItem> items,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            boolean hasUserBudget,
            BigDecimal userBudget,
            boolean withinUserBudget,
            boolean requiresHighValueConfirmation,
            List<String> safetyNotices
    ) {
        public static McpPreview from(PreviewResponse p) {
            boolean hasBudget = p.userBudget() != null;
            return new McpPreview(
                    p.confirmationId() != null ? p.confirmationId().toString() : "",
                    p.expiresAt() != null ? p.expiresAt().toString() : "",
                    nonNull(p.restaurantId()),
                    nonNull(p.restaurantName()),
                    nonNull(p.deliveryAddress()),
                    p.distanceKm(),
                    p.estimatedMinutes(),
                    p.items(),
                    zeroIfNull(p.subtotal()),
                    zeroIfNull(p.deliveryFee()),
                    zeroIfNull(p.taxAmount()),
                    zeroIfNull(p.totalAmount()),
                    hasBudget,
                    zeroIfNull(p.userBudget()),
                    !hasBudget || Boolean.TRUE.equals(p.withinUserBudget()),
                    p.requiresHighValueConfirmation(),
                    p.safetyNotices() != null ? p.safetyNotices() : List.of()
            );
        }
    }

    public record PreviewOrderResult(
            McpPreview preview,
            String nextStep
    ) {}

    public record McpStatusEvent(
            String status,
            String note,
            String changedAt
    ) {
        public static McpStatusEvent from(StatusEvent e) {
            return new McpStatusEvent(
                    nonNull(e.status()),
                    nonNull(e.note()),
                    e.changedAt() != null ? e.changedAt().toString() : ""
            );
        }
    }

    public record McpOrder(
            String id,
            String orderNumber,
            String restaurantId,
            String restaurantName,
            String status,
            boolean cancellable,
            String deliveryAddress,
            int estimatedMinutes,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String cancellationReason,
            String placedAt,
            String updatedAt,
            List<LineItem> items,
            List<McpStatusEvent> timeline
    ) {
        public static McpOrder from(OrderView o) {
            List<McpStatusEvent> events = o.timeline() == null
                    ? List.of()
                    : o.timeline().stream().map(McpStatusEvent::from).toList();
            return new McpOrder(
                    o.id() != null ? o.id().toString() : "",
                    nonNull(o.orderNumber()),
                    nonNull(o.restaurantId()),
                    nonNull(o.restaurantName()),
                    nonNull(o.status()),
                    o.cancellable(),
                    nonNull(o.deliveryAddress()),
                    o.estimatedMinutes(),
                    zeroIfNull(o.subtotal()),
                    zeroIfNull(o.deliveryFee()),
                    zeroIfNull(o.taxAmount()),
                    zeroIfNull(o.totalAmount()),
                    nonNull(o.cancellationReason()),
                    o.placedAt() != null ? o.placedAt().toString() : "",
                    o.updatedAt() != null ? o.updatedAt().toString() : "",
                    o.items() != null ? o.items() : List.of(),
                    events
            );
        }
    }

    public record OrderResult(McpOrder order) {}

    private static String nonNull(String s) {
        return s != null ? s : "";
    }

    private static BigDecimal zeroIfNull(BigDecimal b) {
        return b != null ? b : BigDecimal.ZERO;
    }
}
