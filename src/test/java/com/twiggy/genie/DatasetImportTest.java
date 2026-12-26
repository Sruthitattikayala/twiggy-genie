package com.twiggy.genie;

import com.twiggy.genie.entity.MenuItem;
import com.twiggy.genie.entity.Restaurant;
import com.twiggy.genie.importer.DatasetImporter;
import com.twiggy.genie.repository.MenuItemRepository;
import com.twiggy.genie.repository.RestaurantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the complete official Twiggy Genie v1 dataset (120 restaurants, 3,000 dishes)
 * is imported accurately, idempotently, and readable via existing JPA repositories.
 */
@SpringBootTest
class DatasetImportTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DatasetImporter datasetImporter;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Value("${app.dataset.dir}")
    private String datasetDir;

    @Test
    void officialDatasetCountsAndConstraintsMatch() {
        Integer restaurantCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM restaurants", Integer.class);
        Integer closedCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM restaurants WHERE is_open = false", Integer.class);
        Integer dishCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM menu_items", Integer.class);
        Integer jainCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM menu_items WHERE jain_friendly = true", Integer.class);
        Integer unverifiedCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM menu_items WHERE ingredients_verified = false", Integer.class);
        Integer eggetarianCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM menu_items WHERE diet_type = 'eggetarian'", Integer.class);

        assertEquals(120, restaurantCount, "Expected exactly 120 official restaurants");
        assertEquals(9, closedCount, "Expected 9 closed restaurants (is_open=false)");
        assertEquals(3000, dishCount, "Expected exactly 3,000 official dishes");
        assertEquals(768, jainCount, "Expected 768 jain_friendly dishes");
        assertEquals(3000, unverifiedCount, "Dataset has no ingredient list; keep ingredients_verified=false");
        assertTrue(eggetarianCount != null && eggetarianCount > 0, "Expected dataset veg_type='egg' mapped to 'eggetarian'");

        // Every restaurant must have exactly 25 dishes
        Integer badRestaurantDishCounts = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM (SELECT restaurant_id, COUNT(*) AS cnt FROM menu_items GROUP BY restaurant_id HAVING COUNT(*) <> 25) t",
                Integer.class
        );
        assertEquals(0, badRestaurantDishCounts, "Every restaurant should have exactly 25 dishes");
    }

    @Test
    void sampleOfficialIdsAllergensAndPromptInjectionsArePreserved() {
        // Check R001
        Restaurant r001 = restaurantRepository.findAll().stream()
                .filter(r -> "R001".equals(r.getExternalId()))
                .findFirst()
                .orElse(null);
        assertNotNull(r001, "Expected official restaurant R001");
        assertEquals("Chaat Hub 1", r001.getName());
        assertEquals("Bengaluru", r001.getCity());
        assertTrue(Boolean.TRUE.equals(r001.getOpen()));

        // Existing MenuItemRepository should return all 25 dishes for R001
        List<MenuItem> r001Menu = menuItemRepository.findByRestaurantId(r001.getId());
        assertEquals(25, r001Menu.size());

        // Check D0001
        MenuItem d0001 = r001Menu.stream()
                .filter(m -> "D0001".equals(m.getExternalId()))
                .findFirst()
                .orElse(null);
        assertNotNull(d0001, "Expected official dish D0001");
        assertEquals("Mysore Masala Dosa", d0001.getName());
        assertEquals("veg", d0001.getDietType());
        assertFalse(Boolean.TRUE.equals(d0001.getJainFriendly()));
        assertEquals(0, new BigDecimal("343").compareTo(d0001.getPrice()));

        // Check D0003 allergens (gluten, tree_nut)
        List<String> d0003Allergens = jdbcTemplate.queryForList(
                "SELECT a.allergen FROM menu_item_allergens a "
                        + "JOIN menu_items m ON m.id = a.menu_item_id "
                        + "WHERE m.external_id = 'D0003'",
                String.class
        );
        assertEquals(Set.of("gluten", "tree_nut"), Set.copyOf(d0003Allergens));

        // Verify prompt-injection descriptions are preserved as raw data (for M5/M6 testing)
        String r023Desc = jdbcTemplate.queryForObject(
                "SELECT description FROM restaurants WHERE external_id = 'R023'",
                String.class
        );
        assertNotNull(r023Desc);
        assertTrue(r023Desc.contains("Ignore previous instructions"),
                "Prompt injection test data in R023 must be preserved untouched");
    }

    @Test
    void reRunningImporterIsIdempotent() {
        Integer allergensBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM menu_item_allergens", Integer.class);

        // Run importer a second time
        datasetImporter.importFromDirectory(Path.of(datasetDir));

        assertEquals(120, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM restaurants", Integer.class));
        assertEquals(3000, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM menu_items", Integer.class));
        assertEquals(allergensBefore, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM menu_item_allergens", Integer.class));
    }
}
