package com.twiggy.genie.order;

import com.twiggy.genie.order.OrderDtos.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/preview")
    public PreviewResponse previewOrder(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody(required = false) PreviewRequest request
    ) {
        return orderService.previewOrder(currentUserId(jwt), request);
    }

    @PostMapping("/place")
    public OrderView placeOrder(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody PlaceRequest request
    ) {
        return orderService.placeOrder(currentUserId(jwt), request);
    }

    @GetMapping
    public List<OrderView> listOrders(@AuthenticationPrincipal Jwt jwt) {
        return orderService.listOrders(currentUserId(jwt));
    }

    @GetMapping("/{orderId}")
    public OrderView getOrder(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String orderId
    ) {
        return orderService.trackOrder(currentUserId(jwt), orderId);
    }

    @GetMapping("/{orderId}/track")
    public OrderView trackOrder(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String orderId
    ) {
        return orderService.trackOrder(currentUserId(jwt), orderId);
    }

    @PostMapping("/{orderId}/cancel")
    public OrderView cancelOrder(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String orderId,
            @RequestBody(required = false) CancelRequest request
    ) {
        String reason = request != null ? request.reason() : null;
        return orderService.cancelOrder(currentUserId(jwt), orderId, reason);
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
