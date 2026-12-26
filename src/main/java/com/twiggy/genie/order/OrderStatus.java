package com.twiggy.genie.order;

import com.twiggy.genie.common.ApiException;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Exact Twiggy Genie order lifecycle states.
 */
public enum OrderStatus {
    PLACED,
    ACCEPTED,
    PREPARING,
    OUT_FOR_DELIVERY,
    DELIVERED,
    CANCELLED;

    public static final List<OrderStatus> DELIVERY_FLOW = List.of(
            PLACED, ACCEPTED, PREPARING, OUT_FOR_DELIVERY, DELIVERED
    );

    public boolean canCancel() {
        return this == PLACED || this == ACCEPTED;
    }

    public boolean canTransitionTo(OrderStatus next) {
        if (next == null || this == DELIVERED || this == CANCELLED) {
            return false;
        }
        if (next == CANCELLED) {
            return canCancel();
        }
        return switch (this) {
            case PLACED -> next == ACCEPTED;
            case ACCEPTED -> next == PREPARING;
            case PREPARING -> next == OUT_FOR_DELIVERY;
            case OUT_FOR_DELIVERY -> next == DELIVERED;
            default -> false;
        };
    }

    public static OrderStatus parse(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Order status is required");
        }
        try {
            return OrderStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid order status: " + value);
        }
    }
}
