package com.twiggy.genie;

import com.twiggy.genie.commerce.CatalogController;
import com.twiggy.genie.commerce.CatalogService;
import com.twiggy.genie.commerce.EtaCalculator;
import com.twiggy.genie.commerce.MenuItemDto;
import com.twiggy.genie.commerce.RestaurantDto;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Pure unit tests (no database, no live Gemini API calls) verifying P1 fixes:
 * cross-city ETA fallback protection, multi-token restaurant name search ranking,
 * and GET /api/dishes/search controller delegation.
 */
class CatalogAndEtaP1UnitTest {

    @Test
    void etaCalculatorDoesNotComputeInterCityDistanceWhenCoordinatesAreMissing() {
        EtaCalculator calculator = new EtaCalculator();

        // R001 in Bengaluru (13.04221, 77.61355), user's saved city is Hyderabad (no lat/lng)
        EtaCalculator.EtaResult crossCity = calculator.estimate(
                20,
                new BigDecimal("13.04221"),
                new BigDecimal("77.61355"),
                "Bengaluru",
                new BigDecimal("4.5"),
                null,
                null,
                "Hyderabad"
        );
        // Must use Bengaluru center (~8 km, ~45 min), NOT Hyderabad->Bengaluru (~500 km, >1,200 min)
        assertTrue(crossCity.distanceKm() < 25.0,
                "Expected local Bengaluru distance, got " + crossCity.distanceKm() + " km");
        assertTrue(crossCity.estimatedMinutes() < 90,
                "Expected realistic delivery ETA, got " + crossCity.estimatedMinutes() + " min");

        // Same-city estimate matches restaurant's own city center
        EtaCalculator.EtaResult sameCity = calculator.estimate(
                20,
                new BigDecimal("13.04221"),
                new BigDecimal("77.61355"),
                "Bengaluru",
                new BigDecimal("4.5"),
                null,
                null,
                "Bengaluru"
        );
        assertEquals(sameCity.distanceKm(), crossCity.distanceKm());
        assertEquals(sameCity.estimatedMinutes(), crossCity.estimatedMinutes());

        // Explicit coordinates still compute real Haversine distance
        EtaCalculator.EtaResult exactCoords = calculator.estimate(
                15,
                new BigDecimal("13.04221"),
                new BigDecimal("77.61355"),
                "Bengaluru",
                new BigDecimal("4.5"),
                13.04221,
                77.61355,
                "Bengaluru"
        );
        assertEquals(0.0, exactCoords.distanceKm(), 0.01);
        assertEquals(20, exactCoords.estimatedMinutes()); // 15 prep + 5 min travel buffer
    }

    @Test
    void tokenizeQueryAndRelevanceScoringPrioritizeNameMatches() {
        List<String> tokens = CatalogService.tokenizeQuery("  Spice,  Junction-13!! ");
        assertEquals(List.of("spice", "junction", "13"), tokens);

        RestaurantDto exact = rest("R013", "Spice Junction 13", "North Indian");
        RestaurantDto prefix = rest("R014", "Spice Junction 13 Express", "North Indian");
        RestaurantDto contains = rest("R015", "The Spice Junction 13 Cafe", "North Indian");
        RestaurantDto allTokens = rest("R016", "Junction 13 Royal Spice", "North Indian");
        RestaurantDto cuisineOnly = rest("R017", "Royal Hub 99", "Spice Cuisine");

        String q = "spice junction 13";
        List<String> qTokens = CatalogService.tokenizeQuery(q);

        int sExact = CatalogService.restaurantMatchScore(exact, q, qTokens);
        int sPrefix = CatalogService.restaurantMatchScore(prefix, q, qTokens);
        int sContains = CatalogService.restaurantMatchScore(contains, q, qTokens);
        int sTokens = CatalogService.restaurantMatchScore(allTokens, q, qTokens);
        int sCuisine = CatalogService.restaurantMatchScore(cuisineOnly, q, qTokens);

        assertTrue(sExact < sPrefix);
        assertTrue(sPrefix < sContains);
        assertTrue(sContains < sTokens);
        assertTrue(sTokens < sCuisine);
    }

    @Test
    @SuppressWarnings("unchecked")
    void catalogControllerForwardsGlobalDishSearchParametersAndAllergens() {
        CatalogService catalogService = mock(CatalogService.class);
        MenuItemDto sample = new MenuItemDto(
                "D0001", UUID.randomUUID(), "R001", "Chaat Hub 1", "Masala Dosa",
                "veg", true, 2, new BigDecimal("180"), 20, new BigDecimal("4.5"),
                List.of(), false, true, 35
        );
        when(catalogService.searchDishes(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()
        )).thenReturn(List.of(sample));

        CatalogController controller = new CatalogController(catalogService);
        List<MenuItemDto> result = controller.searchDishes(
                "masala dosa", "Bengaluru", "South Indian", "veg",
                new BigDecimal("300"), 3, "peanut, dairy", true, 48,
                null, null, null
        );

        assertEquals(1, result.size());
        ArgumentCaptor<Set<String>> allergensCaptor = ArgumentCaptor.forClass(Set.class);
        verify(catalogService).searchDishes(
                eq("masala dosa"), eq("Bengaluru"), eq("South Indian"), eq("veg"),
                eq(new BigDecimal("300")), eq(3), allergensCaptor.capture(), eq(true), eq(48),
                isNull(), isNull(), isNull()
        );
        assertEquals(Set.of("peanut", "dairy"), allergensCaptor.getValue());
        // Verify getDish forwards optional userCity/coords
        controller.getDish("D0001", 12.97, 77.59, "Bengaluru");
        verify(catalogService).getDish("D0001", 12.97, 77.59, "Bengaluru");
    }

    @Test
    void globalDishSearchUsesSqlNotExistsForAllergensWithoutOversamplingCap() {
        Set<String> excluded = new java.util.LinkedHashSet<>(List.of("Dairy", " gluten ", "soy", "  "));
        CatalogService.DishSearchQuery built = CatalogService.buildGlobalDishSearchQuery(
                "paneer masala",
                "Bengaluru",
                "North Indian",
                "veg",
                new BigDecimal("400"),
                3,
                excluded,
                true,
                48
        );

        String sql = built.sql();
        assertTrue(sql.contains("NOT EXISTS (SELECT 1 FROM menu_item_allergens mia WHERE mia.menu_item_id = m.id AND LOWER(mia.allergen) IN (?, ?, ?))"),
                "Expected SQL NOT EXISTS allergen filter, got: " + sql);
        assertTrue(sql.contains("r.is_open = true"));
        assertTrue(sql.contains("LOWER(r.city) = ?"));
        assertTrue(sql.contains("LOWER(r.cuisine) LIKE ?"));
        assertTrue(sql.contains("m.diet_type IN ('veg', 'jain')"));
        assertTrue(sql.contains("m.price <= ?"));
        assertTrue(sql.contains("m.spice_level <= ?"));
        assertTrue(sql.contains("ORDER BY m.rating DESC NULLS LAST, m.price ASC LIMIT ?"));

        // Exact limit preserved (no 6x / 720-row oversampling hack)
        assertEquals(48, built.safeLimit());
        assertEquals(48, built.args().get(built.args().size() - 1));
        assertTrue(built.args().contains("dairy"));
        assertTrue(built.args().contains("gluten"));
        assertTrue(built.args().contains("soy"));
    }

    @Test
    void globalDishSearchOmitsNotExistsWhenNoAllergensExcludedAndClampsLimit() {
        CatalogService.DishSearchQuery built = CatalogService.buildGlobalDishSearchQuery(
                null, null, null, "jain", null, null, Set.of(), false, 500
        );

        assertFalse(built.sql().contains("NOT EXISTS"));
        assertFalse(built.sql().contains("r.is_open = true"));
        assertTrue(built.sql().contains("m.jain_friendly = true AND m.diet_type = 'veg'"));
        assertEquals(120, built.safeLimit());
        assertEquals(120, built.args().get(built.args().size() - 1));
    }

    private RestaurantDto rest(String id, String name, String cuisine) {
        return new RestaurantDto(
                id, UUID.randomUUID(), name, "Bengaluru", cuisine, "desc",
                new BigDecimal("4.3"), "9-22", true, 2, new BigDecimal("40"),
                20, 3.0, 32, new BigDecimal("12.97"), new BigDecimal("77.59")
        );
    }
}
