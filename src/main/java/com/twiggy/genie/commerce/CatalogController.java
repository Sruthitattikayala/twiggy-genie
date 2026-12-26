package com.twiggy.genie.commerce;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Extended commerce catalog endpoints alongside existing RestaurantController (GET /api/restaurants).
 */
@RestController
@RequestMapping("/api")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/restaurants/search")
    public List<RestaurantDto> searchRestaurants(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String cuisine,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false) Integer maxPriceBand,
            @RequestParam(required = false) Boolean openOnly,
            @RequestParam(required = false) Integer maxEtaMinutes,
            @RequestParam(required = false) Double userLat,
            @RequestParam(required = false) Double userLng,
            @RequestParam(required = false) String userCity
    ) {
        return catalogService.searchRestaurants(
                query, city, cuisine, minRating, maxPriceBand,
                openOnly, maxEtaMinutes, userLat, userLng, userCity
        );
    }

    @GetMapping("/restaurants/cities")
    public List<String> getCities() {
        return catalogService.getCities();
    }

    @GetMapping("/restaurants/cuisines")
    public List<String> getCuisines() {
        return catalogService.getCuisines();
    }

    @GetMapping("/restaurants/{restaurantId}")
    public RestaurantDto getRestaurant(
            @PathVariable String restaurantId,
            @RequestParam(required = false) Double userLat,
            @RequestParam(required = false) Double userLng,
            @RequestParam(required = false) String userCity
    ) {
        return catalogService.getRestaurant(restaurantId, userLat, userLng, userCity);
    }

    @GetMapping("/restaurants/{restaurantId}/menu")
    public List<MenuItemDto> getMenu(
            @PathVariable String restaurantId,
            @RequestParam(required = false) String diet,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Integer maxSpice,
            @RequestParam(required = false) String excludeAllergens,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) Double userLat,
            @RequestParam(required = false) Double userLng,
            @RequestParam(required = false) String userCity
    ) {
        Set<String> excluded = parseCsvSet(excludeAllergens);
        return catalogService.getMenu(
                restaurantId, diet, maxPrice, maxSpice, excluded, query, userLat, userLng, userCity
        );
    }

    @GetMapping("/dishes/search")
    public List<MenuItemDto> searchDishes(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String cuisine,
            @RequestParam(required = false) String diet,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Integer maxSpice,
            @RequestParam(required = false) String excludeAllergens,
            @RequestParam(required = false) Boolean openOnly,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) Double userLat,
            @RequestParam(required = false) Double userLng,
            @RequestParam(required = false) String userCity
    ) {
        Set<String> excluded = parseCsvSet(excludeAllergens);
        return catalogService.searchDishes(
                query, city, cuisine, diet, maxPrice, maxSpice,
                excluded, openOnly, limit, userLat, userLng, userCity
        );
    }

    @GetMapping("/dishes/{dishId}")
    public MenuItemDto getDish(
            @PathVariable String dishId,
            @RequestParam(required = false) Double userLat,
            @RequestParam(required = false) Double userLng,
            @RequestParam(required = false) String userCity
    ) {
        return catalogService.getDish(dishId, userLat, userLng, userCity);
    }

    private Set<String> parseCsvSet(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
