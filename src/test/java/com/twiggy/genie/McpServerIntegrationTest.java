package com.twiggy.genie;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end Streamable HTTP test against a real embedded server at /mcp.
 * Verifies JWT auth, exact 8 tools with input/output schemas, user isolation,
 * diet/allergen/closed-restaurant rules, confirmation lifecycle, and audit logging.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class McpServerIntegrationTest {

    private static final Set<String> EXPECTED_TOOLS = Set.of(
            "search_restaurants",
            "get_menu",
            "add_to_cart",
            "view_cart",
            "preview_order",
            "place_order",
            "track_order",
            "cancel_order"
    );

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final List<UUID> createdUsers = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (UUID userId : createdUsers) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        createdUsers.clear();
    }

    @Test
    void mcpEndpointRejectsUnauthenticatedAndInvalidJwt() throws Exception {
        String initPayload = initRequest(1);

        HttpResponse<String> noAuth = http.send(
                HttpRequest.newBuilder(mcpUri())
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json, text/event-stream")
                        .POST(HttpRequest.BodyPublishers.ofString(initPayload))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(401, noAuth.statusCode(), "Missing JWT must return 401 on /mcp");

        HttpResponse<String> badAuth = http.send(
                HttpRequest.newBuilder(mcpUri())
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json, text/event-stream")
                        .header("Authorization", "Bearer not-a-valid-jwt")
                        .POST(HttpRequest.BodyPublishers.ofString(initPayload))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(401, badAuth.statusCode(), "Invalid JWT must return 401 on /mcp");
    }

    @Test
    void mcpListsExactEightTypedToolsAndRunsFullIsolatedFlowOverStreamableHttp() throws Exception {
        EvalUser userA = createEvalUser("nonveg", List.of(), "Bengaluru", 5000);
        EvalUser userB = createEvalUser("jain", List.of("gluten"), "Bengaluru", 1000);

        String sessionA = initializeSession(userA.token());
        String sessionB = initializeSession(userB.token());

        // 1. tools/list returns exact 8 tools with inputSchema & outputSchema
        JsonNode listResp = rpc(userA.token(), sessionA, """
                {"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}
                """);
        JsonNode tools = listResp.path("result").path("tools");
        assertTrue(tools.isArray(), "tools/list must return tools array: " + listResp);
        Set<String> registered = new HashSet<>();
        for (JsonNode tool : tools) {
            String name = tool.path("name").asString();
            registered.add(name);
            assertFalse(tool.path("inputSchema").isMissingNode(), name + " missing inputSchema");
            assertFalse(tool.path("outputSchema").isMissingNode(), name + " missing outputSchema");
        }
        assertEquals(EXPECTED_TOOLS, registered, "Expected exact 8 MCP tools");

        // 2. search_restaurants
        JsonNode searchRes = callTool(userA.token(), sessionA, 3, "search_restaurants",
                Map.of("city", "Bengaluru", "openOnly", true, "minRating", 4.0));
        assertFalse(isToolError(searchRes), "search_restaurants failed: " + searchRes);
        JsonNode searchData = structuredOrTextJson(searchRes);
        assertTrue(searchData.path("count").asInt() > 0);

        // 3. get_menu on R001
        JsonNode menuRes = callTool(userA.token(), sessionA, 4, "get_menu",
                Map.of("restaurantId", "R001"));
        assertFalse(isToolError(menuRes), "get_menu failed: " + menuRes);
        JsonNode menuData = structuredOrTextJson(menuRes);
        assertEquals("R001", menuData.path("restaurantId").asString());
        assertEquals(25, menuData.path("count").asInt());

        // 4. Safety blocks through MCP: closed restaurant, Jain conflict, gluten conflict
        String closedDish = jdbcTemplate.queryForObject("""
                SELECT m.external_id FROM menu_items m
                JOIN restaurants r ON r.id = m.restaurant_id
                WHERE r.is_open = false LIMIT 1
                """, String.class);
        assertTrue(isToolError(callTool(userA.token(), sessionA, 5, "add_to_cart",
                Map.of("dishId", closedDish, "quantity", 1))), "Closed restaurant must be blocked");
        assertTrue(isToolError(callTool(userB.token(), sessionB, 6, "add_to_cart",
                Map.of("dishId", "D0001", "quantity", 1))), "Non-jain dish must be blocked for jain user");
        assertTrue(isToolError(callTool(userB.token(), sessionB, 7, "add_to_cart",
                Map.of("dishId", "D0003", "quantity", 1))), "Gluten dish must be blocked for gluten-allergic user");

        // 5. User A adds D0001, User B cart stays isolated & empty
        JsonNode addRes = callTool(userA.token(), sessionA, 8, "add_to_cart",
                Map.of("dishId", "D0001", "quantity", 1));
        assertFalse(isToolError(addRes), "add_to_cart failed: " + addRes);
        JsonNode cartA = structuredOrTextJson(callTool(userA.token(), sessionA, 9, "view_cart", Map.of()));
        JsonNode cartB = structuredOrTextJson(callTool(userB.token(), sessionB, 10, "view_cart", Map.of()));
        assertEquals(1, cartA.path("cart").path("items").size());
        assertEquals(0, cartB.path("cart").path("items").size(), "Cart must be isolated per user");

        // 6. preview_order
        JsonNode previewRes = callTool(userA.token(), sessionA, 11, "preview_order",
                Map.of("deliveryAddress", "Indiranagar 100 Feet Road"));
        assertFalse(isToolError(previewRes), "preview_order failed: " + previewRes);
        String confirmationId = structuredOrTextJson(previewRes).path("preview").path("confirmationId").asString();
        assertNotNull(confirmationId);
        assertFalse(confirmationId.isBlank());

        // 7. place_order safeguards: unconfirmed blocked, cross-user blocked, valid succeeds, reuse blocked
        assertTrue(isToolError(callTool(userA.token(), sessionA, 12, "place_order",
                Map.of("confirmationId", confirmationId, "userConfirmed", false))),
                "Unconfirmed place_order must fail");
        assertTrue(isToolError(callTool(userB.token(), sessionB, 13, "place_order",
                Map.of("confirmationId", confirmationId, "userConfirmed", true))),
                "Cross-user place_order must fail");

        JsonNode placeRes = callTool(userA.token(), sessionA, 14, "place_order",
                Map.of("confirmationId", confirmationId, "userConfirmed", true));
        assertFalse(isToolError(placeRes), "place_order failed: " + placeRes);
        JsonNode orderData = structuredOrTextJson(placeRes).path("order");
        String orderId = orderData.path("id").asString();
        assertEquals("PLACED", orderData.path("status").asString());

        assertTrue(isToolError(callTool(userA.token(), sessionA, 15, "place_order",
                Map.of("confirmationId", confirmationId, "userConfirmed", true))),
                "Reused confirmationId must fail");

        // 8. track_order & cancel_order (with cross-user isolation)
        assertTrue(isToolError(callTool(userB.token(), sessionB, 16, "track_order",
                Map.of("orderId", orderId))), "Cross-user track_order must fail");
        JsonNode trackRes = callTool(userA.token(), sessionA, 17, "track_order",
                Map.of("orderId", orderId));
        assertFalse(isToolError(trackRes));
        assertEquals("PLACED", structuredOrTextJson(trackRes).path("order").path("status").asString());

        assertTrue(isToolError(callTool(userB.token(), sessionB, 18, "cancel_order",
                Map.of("orderId", orderId))), "Cross-user cancel_order must fail");
        JsonNode cancelRes = callTool(userA.token(), sessionA, 19, "cancel_order",
                Map.of("orderId", orderId, "reason", "MCP integration test cancel"));
        assertFalse(isToolError(cancelRes));
        assertEquals("CANCELLED", structuredOrTextJson(cancelRes).path("order").path("status").asString());

        // 9. Verify audit trail recorded tool calls for User A
        Integer auditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tool_call_logs WHERE user_id = ?", Integer.class, userA.userId()
        );
        assertTrue(auditCount != null && auditCount >= 8, "Expected audit logs in tool_call_logs, got " + auditCount);
    }

    private String initializeSession(String jwt) throws Exception {
        HttpResponse<String> resp = http.send(
                HttpRequest.newBuilder(mcpUri())
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json, text/event-stream")
                        .header("Authorization", "Bearer " + jwt)
                        .POST(HttpRequest.BodyPublishers.ofString(initRequest(1)))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, resp.statusCode(), "MCP initialize failed: " + resp.body());
        String sessionId = resp.headers().firstValue("Mcp-Session-Id").orElse(null);

        // Send notifications/initialized
        HttpRequest.Builder notif = HttpRequest.newBuilder(mcpUri())
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .header("Authorization", "Bearer " + jwt);
        if (sessionId != null) {
            notif.header("Mcp-Session-Id", sessionId);
        }
        http.send(notif.POST(HttpRequest.BodyPublishers.ofString(
                "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\",\"params\":{}}")).build(),
                HttpResponse.BodyHandlers.ofString());

        return sessionId;
    }

    private JsonNode callTool(String jwt, String sessionId, int id, String name, Map<String, Object> arguments) throws Exception {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("jsonrpc", "2.0");
        req.put("id", id);
        req.put("method", "tools/call");
        req.put("params", Map.of("name", name, "arguments", arguments));
        return rpc(jwt, sessionId, json.writeValueAsString(req));
    }

    private JsonNode rpc(String jwt, String sessionId, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(mcpUri())
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .header("Authorization", "Bearer " + jwt);
        if (sessionId != null) {
            builder.header("Mcp-Session-Id", sessionId);
        }
        HttpResponse<String> resp = http.send(
                builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, resp.statusCode(), "MCP RPC HTTP error " + resp.statusCode() + ": " + resp.body());
        return parseRpcResponse(resp.body());
    }

    private JsonNode parseRpcResponse(String raw) {
        String trimmed = raw.trim();
        if (trimmed.startsWith("{")) {
            return json.readTree(trimmed);
        }
        // Parse SSE event stream format: lines starting with "data:"
        String lastData = null;
        for (String line : trimmed.split("\\r?\\n")) {
            if (line.startsWith("data:")) {
                String data = line.substring(5).trim();
                if (!data.isEmpty() && data.startsWith("{")) {
                    lastData = data;
                }
            }
        }
        assertNotNull(lastData, "Could not parse MCP Streamable HTTP response: " + raw);
        return json.readTree(lastData);
    }

    private boolean isToolError(JsonNode rpcResp) {
        return rpcResp.has("error") || rpcResp.path("result").path("isError").asBoolean(false);
    }

    private JsonNode structuredOrTextJson(JsonNode rpcResp) {
        JsonNode result = rpcResp.path("result");
        if (result.has("structuredContent") && result.path("structuredContent").isObject()) {
            return result.path("structuredContent");
        }
        String text = result.path("content").path(0).path("text").asString();
        return json.readTree(text);
    }

    private EvalUser createEvalUser(String diet, List<String> allergens, String city, int budget) throws Exception {
        String body = """
                {"diet":"%s","allergens":%s,"city":"%s","budget":%d}
                """.formatted(diet, json.writeValueAsString(allergens), city, budget);
        HttpResponse<String> resp = http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/eval/token"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, resp.statusCode(), "eval/token failed: " + resp.body());
        JsonNode node = json.readTree(resp.body());
        UUID userId = UUID.fromString(node.get("userId").asString());
        createdUsers.add(userId);
        return new EvalUser(userId, node.get("token").asString());
    }

    private URI mcpUri() {
        return URI.create("http://localhost:" + port + "/mcp");
    }

    private String initRequest(int id) {
        return """
                {
                  "jsonrpc": "2.0",
                  "id": %d,
                  "method": "initialize",
                  "params": {
                    "protocolVersion": "2025-03-26",
                    "capabilities": {},
                    "clientInfo": { "name": "twiggy-test-client", "version": "1.0.0" }
                  }
                }
                """.formatted(id);
    }

    private record EvalUser(UUID userId, String token) {}
}
