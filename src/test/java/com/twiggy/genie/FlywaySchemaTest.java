package com.twiggy.genie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies Flyway actually ran V1__schema.sql against PostgreSQL and that
 * required competition constraints (4 diet types + order lifecycle statuses)
 * are enforced at the database layer.
 */
@SpringBootTest
class FlywaySchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void allExpectedTablesAndFlywayVersionExist() {
        List<String> versions = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = true",
                String.class
        );
        assertTrue(versions.contains("1"), "Expected Flyway migration V1 to be applied");

        List<String> tables = jdbcTemplate.queryForList(
                "SELECT tablename FROM pg_tables WHERE schemaname = 'public'",
                String.class
        );

        Set<String> expectedTables = Set.of(
                "users",
                "user_preferences",
                "user_allergens",
                "restaurants",
                "menu_items",
                "menu_item_allergens",
                "carts",
                "cart_items",
                "order_confirmation_tokens",
                "orders",
                "order_items",
                "order_status_history",
                "chat_messages",
                "tool_call_logs"
        );
        assertTrue(tables.containsAll(expectedTables), "Missing tables: " + expectedTables);
    }

    @Test
    void dietAndOrderStatusCheckConstraintsAreEnforced() {
        UUID userId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO users (id, full_name, email, password_hash) VALUES (?, ?, ?, ?)",
                userId, "Schema Test User", "schema-" + userId + "@example.com", "hashed"
        );

        // All 4 required competition diet types must succeed
        for (String diet : List.of("veg", "jain", "eggetarian", "nonveg")) {
            jdbcTemplate.update(
                    "INSERT INTO user_preferences (user_id, diet_type) VALUES (?, ?) "
                            + "ON CONFLICT (user_id) DO UPDATE SET diet_type = EXCLUDED.diet_type",
                    userId, diet
            );
        }

        // Invalid diet type must fail
        assertThrows(Exception.class, () -> jdbcTemplate.update(
                "UPDATE user_preferences SET diet_type = 'keto' WHERE user_id = ?", userId
        ));

        // Verify order status check constraint accepts all required lifecycle states
        UUID restaurantId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO restaurants (id, name, cuisine) VALUES (?, ?, ?)",
                restaurantId, "Test Kitchen", "Indian"
        );

        for (String status : List.of("PLACED", "ACCEPTED", "PREPARING", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED")) {
            UUID orderId = UUID.randomUUID();
            jdbcTemplate.update(
                    "INSERT INTO orders (id, order_number, user_id, restaurant_id, status, delivery_address, "
                            + "estimated_minutes, subtotal_amount, delivery_fee, tax_amount, total_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    orderId, "ORD-" + orderId.toString().substring(0, 8), userId, restaurantId,
                    status, "Test Address", 30, 100, 30, 5, 135
            );
        }

        Integer orderCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM orders WHERE user_id = ?", Integer.class, userId
        );
        assertEquals(6, orderCount);

        // Invalid order status must fail
        assertThrows(Exception.class, () -> jdbcTemplate.update(
                "INSERT INTO orders (order_number, user_id, restaurant_id, status, delivery_address, "
                        + "estimated_minutes, subtotal_amount, delivery_fee, tax_amount, total_amount) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "ORD-BAD-" + userId.toString().substring(0, 4), userId, restaurantId,
                "UNKNOWN_STATUS", "Test Address", 30, 100, 30, 5, 135
        ));

        // Clean up test rows
        jdbcTemplate.update("DELETE FROM orders WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM restaurants WHERE id = ?", restaurantId);
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
    }
}
