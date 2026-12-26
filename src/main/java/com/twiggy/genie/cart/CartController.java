
package com.twiggy.genie.cart;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public CartResponse viewCart(@AuthenticationPrincipal Jwt jwt) {
        return cartService.viewCart(currentUserId(jwt));
    }

    @PostMapping("/items")
    public CartResponse addItem(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AddToCartRequest req
    ) {
        return cartService.addItem(
                currentUserId(jwt),
                req.dishId(),
                req.quantity(),
                req.recipientType()
        );
    }

    @PutMapping("/items/{dishId}")
    public CartResponse updateItem(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String dishId,
            @Valid @RequestBody UpdateCartItemRequest req
    ) {
        return cartService.updateItemQuantity(
                currentUserId(jwt),
                dishId,
                req.quantity()
        );
    }

    @DeleteMapping("/items/{dishId}")
    public CartResponse removeItem(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String dishId
    ) {
        return cartService.removeItem(currentUserId(jwt), dishId);
    }

    @DeleteMapping
    public CartResponse clearCart(@AuthenticationPrincipal Jwt jwt) {
        return cartService.clearCart(currentUserId(jwt));
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
