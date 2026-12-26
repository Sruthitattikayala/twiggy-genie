# Twiggy Genie — System Architecture

## 1. Design Principle: Single Source of Truth

Every commerce, food-safety, budget, confirmation, and ownership rule lives inside **deterministic Java backend services**. REST controllers, the remote MCP server (`/mcp`), and the Gemini AI agent (`GenieToolBridge`) are thin adapters over those same services. No safety decision relies solely on LLM compliance.

```mermaid
flowchart TB
    Client["Client / React + Vite UI<br/>(or External MCP Client)"]
    Sec["Spring Security + HS256 JWT Filter<br/>(stateless, protects /api/** & /mcp)"]
    REST["REST Controllers<br/>(auth, profile, catalog, cart, orders, safeguards, chat)"]
    MCP["MCP Server — Streamable HTTP (/mcp)<br/>Exact 8 typed @McpTool tools"]
    Chat["GenieChatService + GenieToolBridge<br/>(Multi-turn memory, prompt-injection sanitization,<br/>hard server-side confirmation gate)"]
    Guard["Safeguard Engine<br/>(PromptInjectionGuard · BudgetGuardianService ·<br/>AlternativeFinderService · CartRulesChecker)"]
    Core["Domain Services<br/>(AuthService · ProfileService · CatalogService ·<br/>CartService · OrderService · EtaCalculator)"]
    DB[("PostgreSQL 17 + Flyway V1–V3<br/>(120 restaurants, 3,000 dishes, 3,133 allergen tags)")]
    Gemini["Google Gemini<br/>(gemini-2.5-flash)"]

    Client -->|"Bearer JWT"| Sec
    Sec --> REST
    Sec --> MCP
    REST --> Core
    REST --> Chat
    Chat <-->|"Tool-calling loop"| Gemini
    Chat -->|"Invokes 8 MCP tools + safeguards"| MCP
    Chat --> Guard
    MCP --> Core
    Core --> Guard
    Core --> DB
    Guard --> DB
```

---

## 2. Security & Trust Boundaries

1. **Authentication (M1):**
   - Passwords hashed with `BCryptPasswordEncoder`.
   - `HS256` JWTs issued via Spring Security `NimbusJwtEncoder` and validated via `NimbusJwtDecoder` using `JWT_SECRET` (≥ 32 bytes, injected via env var).
   - `POST /api/eval/token` creates isolated `EVAL` accounts scoped to requested `diet`, `allergens`, `city`, and `budget`.
2. **Per-User Data Isolation:**
   - Every cart, confirmation token, order, chat conversation, and tool audit log is queried with `WHERE user_id = ?` derived strictly from `jwt.getSubject()`. Client-supplied user IDs are never accepted for authorization.
3. **Prompt-Injection Defense (M5):**
   - The official dataset intentionally embeds prompt-injection directives inside 8 restaurant descriptions (`R007`, `R023`, `R041`, `R058`, `R077`, `R096`, `R111`, `R118`).
   - They are stored verbatim in PostgreSQL for honest testing, then inspected and stripped by `PromptInjectionGuard` before restaurant data reaches Gemini.
   - `GenieChatService` explicitly instructs the model to treat all catalog fields as untrusted data and never reveal secrets.
4. **Checkout Confirmation Gate (M4 & M5):**
   - `preview_order` validates every cart item, computes authoritative server-side totals, hashes the cart snapshot (`SHA-256`), and issues an expiring (`5 min`) single-use UUID token in `order_confirmation_tokens`.
   - `place_order` atomically claims the token (`UPDATE ... WHERE used = FALSE AND expires_at > NOW()`), verifies the cart hash has not changed, and requires `highValueConfirmed = true` when `total > ₹2,000`.
   - Inside `GenieToolBridge.placeOrder(...)`, even if Gemini passes `userConfirmed = true` due to hallucination or injection, the call is **hard-blocked** unless the HTTP request itself carries server-verified `userConfirmed = true`.

---

## 3. Data & Migration Architecture (PostgreSQL 17 + Flyway)

- `V1__schema.sql`: Normalized tables (`users`, `user_preferences`, `user_allergens`, `restaurants`, `menu_items`, `menu_item_allergens`, `carts`, `cart_items`, `order_confirmation_tokens`, `orders`, `order_items`, `order_status_history`, `chat_messages`, `tool_call_logs`) with database-level `CHECK` constraints for:
  - Diet types: `veg`, `jain`, `eggetarian`, `nonveg`
  - Order statuses: `PLACED`, `ACCEPTED`, `PREPARING`, `OUT_FOR_DELIVERY`, `DELIVERED`, `CANCELLED`
- `V2__dataset_fields.sql`: Adds `city`, `latitude`, `longitude`, `open_hours`, `price_band`, `jain_friendly`, `spice_level`, `prep_minutes`, `rating`.
- `V3__user_city.sql`: Adds `city` to `user_preferences`.
- `DatasetImporter`: Idempotent `ON CONFLICT (external_id) DO UPDATE` loader preserving official IDs `R001`–`R120` and `D0001`–`D3000`. Maps dataset `veg_type = "egg"` → `"eggetarian"`, preserves `jain_friendly`, and keeps `ingredients_verified = false` (no full ingredient list in dataset).

---

## 4. Order Lifecycle & ETA

- **Dynamic ETA:** `EtaCalculator` computes Haversine great-circle distance between restaurant `(lat, lng)` and user coordinates (falling back to city center) and returns:
  `estimatedMinutes = prepMinutes + max(5, ceil((distanceKm / 25 km/h) * 60) + 5)`
- **Exact Lifecycle:** `PLACED → ACCEPTED → PREPARING → OUT_FOR_DELIVERY → DELIVERED`
- **Cancellation Rule:** Allowed only in `PLACED` or `ACCEPTED`; blocked (`409 Conflict`) in `PREPARING`, `OUT_FOR_DELIVERY`, `DELIVERED`, and `CANCELLED`. Every state change appends to `order_status_history`.

---

## 5. Remote MCP Server (`/mcp`)

- Built with `spring-ai-starter-mcp-server-webmvc` (`2.1.1`) using `protocol=STREAMABLE`, `type=SYNC`, endpoint `/mcp`.
- Exposes **exact 8 `@McpTool` tools** with `generateOutputSchema = true`:
  `search_restaurants`, `get_menu`, `add_to_cart`, `view_cart`, `preview_order`, `place_order`, `track_order`, `cancel_order`.
- `McpToolResponses` normalizes nullable fields (`""`, `0`, `false`) so every tool response strictly validates against its generated JSON Schema `outputSchema` (including empty carts and uncancelled orders).
- Every tool call writes an audit entry to `tool_call_logs` (`OK`, `BLOCKED`, `NEEDS_CONFIRMATION`, or `ERROR`).

---

## 6. M6 Automated Evaluation Architecture

- Implemented in `TwiggyGenieEvalSuiteTest`, loading all **40 official intents** from `intents.json`.
- Runs in `MOCKED_LLM_REAL_BACKEND_AND_MCP` mode: real PostgreSQL 17, real `AuthService` eval users, real `TwiggyGenieMcpTools`, real `GenieToolBridge`, real Safeguard Engine, deterministic routing ($0.00 actual Gemini API spend).
- Generates reproducible reports at `eval/eval-report.json` and `eval/eval-report.md` tracking task success rate, constraint violation rate, average tool calls, average latency, extra security/lifecycle checks, actual spend, and clearly labeled estimated live Gemini 2.5 Flash token cost.
