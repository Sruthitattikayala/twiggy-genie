
package com.twiggy.genie.order;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record OrderDtos() {

    public record PreviewRequest(
            String deliveryAddress,
            Double userLat,
            Double userLng,
            String userCity
    ) {}

    public record PreviewResponse(
            UUID confirmationId,
            OffsetDateTime expiresAt,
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
            BigDecimal userBudget,
            Boolean withinUserBudget,
            boolean requiresHighValueConfirmation,
            List<String> safetyNotices
    ) {}

    public record PlaceRequest(
            UUID confirmationId,
            boolean userConfirmed,
            Boolean highValueConfirmed,
            String deliveryAddress
    ) {}

    public record CancelRequest(String reason) {}

    public record LineItem(
            String dishId,
            String name,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal,
            String dietType,
            List<String> allergens,
            String recipientType
    ) {}

    public record StatusEvent(
            String status,
            String note,
            OffsetDateTime changedAt
    ) {}

    public record OrderView(
            UUID id,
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
            OffsetDateTime placedAt,
            OffsetDateTime updatedAt,
            List<LineItem> items,
            List<StatusEvent> timeline
    ) {}
}
