# Twiggy Genie — Trust-First AI Food Ordering Assistant

India AI Open — Round 2 (AI Engineer, Build)

Twiggy Genie is a full backend commerce platform, authenticated remote MCP server (Streamable HTTP at `/mcp`), multi-turn Google Gemini AI ordering assistant, deterministic food-safety & prompt-injection safeguard engine, and automated M6 evaluation suite built with **Java 21**, **Spring Boot 4.2.1**, **Spring AI 2.1.1**, and **PostgreSQL 17**.

> **Status:** Backend Phases 1–5 + M6 Evaluation Suite are implemented and verified (**19/19 Maven tests passing**). The React + Vite frontend is planned as the next phase.

---

## Features & Competition Requirements (M1–M6)

| Requirement | Status | Implementation |
| :--- | :---: | :--- |
| **M1** Authentication & user profiles | Done | BCrypt password hashing, HS256 JWT (`POST /api/auth/register`, `POST /api/auth/login`), `POST /api/eval/token` (`veg`, `jain`, `eggetarian`, `nonveg`), `GET/PUT /api/profile` |
| **M2** Commerce API, filtering, ETA & lifecycle | Done | 120 official restaurants (`R001`–`R120`), 3,000 dishes (`D0001`–`D3000`), Haversine ETA, user-scoped carts, exact lifecycle `PLACED → ACCEPTED → PREPARING → OUT_FOR_DELIVERY → DELIVERED` (+ `CANCELLED` in `PLACED`/`ACCEPTED`) |
| **M3** Authenticated MCP server (`/mcp`) | Done | Streamable HTTP (`2025-03-26`) with exact 8 typed tools (`inputSchema` + null-safe `outputSchema`), per-user JWT auth, `tool_call_logs` audit trail |
| **M4** AI agent & explicit confirmation | Done | Multi-turn Gemini orchestrator (`POST /api/chat`), conversation memory (`chat_messages`), clarifying questions, expiring single-use `confirmationId` from `preview_order`, server-side confirmation gate |
| **M5** Diet, allergen, budget & prompt-injection safeguards | Done | Backend-enforced diet & allergen checks, `ingredients_verified = false` honesty notices, `> ₹2,000` extra high-value confirmation (`BudgetGuardianService`), `PromptInjectionGuard`, `AlternativeFinderService` |
| **M6** Automated evaluation (25+ intents) | Done | All **40 official intents** (`intents.json`) + 8 catalog prompt-injection checks + full lifecycle check generating JSON & Markdown reports |

---

## Project Structure

```text
twiggy-genie/
├── docker-compose.yml                    # PostgreSQL 17 with persistent named volume
├── .env.example                          # Environment variable template (no real secrets)
├── pom.xml                               # Spring Boot 4.2.1, Spring AI 2.1.1, Java 21
├── ARCHITECTURE.md                       # Detailed system architecture & security design
├── eval/
│   ├── eval-report.json                  # Machine-readable M6 evaluation report
│   └── eval-report.md                    # Human-readable M6 evaluation report
├── src/main/
│   ├── java/com/twiggy/genie/
│   │   ├── auth/                         # Register, login, JWT issuer, POST /api/eval/token
│   │   ├── user/                         # User entity, preferences, allergens, ProfileController
│   │   ├── entity/                       # Preserved Restaurant & MenuItem JPA entities
│   │   ├── repository/                   # Preserved JPA repositories
│   │   ├── service/ & controller/        # Preserved HelloController & RestaurantController
│   │   ├── importer/                     # Idempotent official JSON dataset importer
│   │   ├── commerce/                     # Search, filtering, menus, Haversine ETA
│   │   ├── cart/                         # User-scoped cart & deterministic diet/allergen rules
│   │   ├── order/                        # Two-step confirmation tokens, order lifecycle & cancel
│   │   ├── safeguard/                    # PromptInjectionGuard, BudgetGuardian, AlternativeFinder
│   │   ├── mcp/                          # Exact 8 @McpTool tools over Streamable HTTP (/mcp)
│   │   ├── chat/                         # Multi-turn Gemini orchestrator & live tool trace
│   │   ├── common/                       # DietType enum, ApiException, GlobalExceptionHandler
│   │   └── config/                       # SecurityConfig & JwtConfig
│   └── resources/
│       ├── application.properties        # Env-var driven configuration (zero hardcoded secrets)
│       └── db/migration/                 # Flyway V1__schema, V2__dataset_fields, V3__user_city
└── src/test/java/com/twiggy/genie/       # Unit, integration, Streamable HTTP MCP & M6 eval tests
```

---

## Local Setup

### Prerequisites
- **Java 21+** (verified on Temurin JDK 25 targeting Java 21)
- **Maven 3.9+** (or `./mvnw`)
- **Docker Desktop** (for PostgreSQL 17)
- Official Twiggy Genie v1 dataset (`restaurants.json`, `dishes.json`, `intents.json`)

### 1. Configure Environment Variables
Copy `.env.example` to `.env` and fill in your private values (`.env` is gitignored — never commit it):

```powershell
Copy-Item .env.example .env
```

Required variables:
- `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- `JWT_SECRET` (random string, at least 32 characters)
- `GEMINI_API_KEY`, `GEMINI_MODEL` (default `gemini-2.5-flash`)
- `APP_DATASET_DIR` (defaults to your extracted `twiggy_genie_v1` path)

### 2. Start PostgreSQL 17
```powershell
docker compose up -d
docker compose ps
```

### 3. Load `.env` and Run the Application
Spring Boot does not auto-load `.env` files, so load it into your PowerShell session first:

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim(), 'Process')
    }
}
mvn spring-boot:run
```

On startup:
- Flyway applies migrations `V1`, `V2`, and `V3`.
- `DatasetImportRunner` idempotently loads all **120 restaurants**, **3,000 dishes**, and **3,133 allergen rows**.
- Swagger UI is available at `http://localhost:8080/swagger-ui.html`.
- Remote MCP Server (Streamable HTTP) listens at `http://localhost:8080/mcp`.

---

## API Endpoints

### Auth & Evaluation (Public)
| Method | Path | Description |
| :--- | :--- | :--- |
| `POST` | `/api/auth/register` | Register a new user (BCrypt password hash) |
| `POST` | `/api/auth/login` | Authenticate and receive Bearer JWT |
| `POST` | `/api/eval/token` | Issue isolated eval JWT (`diet`: `veg`, `jain`, `eggetarian`, `nonveg`; `allergens`; `city`; `budget`) |

### Catalog (Public)
| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/api/restaurants` | List all restaurants |
| `GET` | `/api/restaurants/search` | Filter by `query`, `city`, `cuisine`, `minRating`, `maxPriceBand`, `openOnly`, `maxEtaMinutes` + Haversine ETA |
| `GET` | `/api/restaurants/cities` | List 6 official cities |
| `GET` | `/api/restaurants/cuisines` | List 8 official cuisines |
| `GET` | `/api/restaurants/{restaurantId}` | Restaurant details by `R001` or UUID |
| `GET` | `/api/restaurants/{restaurantId}/menu` | Filtered menu (`diet`, `maxPrice`, `maxSpice`, `excludeAllergens`, `query`) |
| `GET` | `/api/dishes/{dishId}` | Dish lookup by `D0001` or UUID |

### User-Scoped Endpoints (Bearer JWT Required)
| Method | Path | Description |
| :--- | :--- | :--- |
| `GET / PUT` | `/api/profile` | View or update address, city, diet, allergens, default budget |
| `GET / DELETE` | `/api/cart` | View or clear cart (with safety notices & budget check) |
| `POST` | `/api/cart/items` | Add item (enforces open restaurant, single-restaurant, diet & allergens) |
| `PUT / DELETE` | `/api/cart/items/{dishId}` | Update quantity (`0` removes) or remove item |
| `POST` | `/api/orders/preview` | Validate cart & issue expiring single-use `confirmationId` |
| `POST` | `/api/orders/place` | Place order (requires `userConfirmed=true`; `highValueConfirmed=true` if `> ₹2,000`) |
| `GET` | `/api/orders` | User order history |
| `GET` | `/api/orders/{orderId}/track` | Order status and lifecycle timeline |
| `POST` | `/api/orders/{orderId}/cancel` | Cancel order (only permitted in `PLACED` or `ACCEPTED`) |
| `GET` | `/api/safeguards/alternatives/{dishId}` | Safe diet/allergen/budget-compliant alternative dishes |
| `GET` | `/api/safeguards/budget` | Current cart budget & `> ₹2,000` assessment |
| `POST` | `/api/chat` | Multi-turn Genie AI chat returning reply, tool trace, cart, preview & alternatives |
| `GET` | `/api/chat/conversations` | List user's chat conversations |
| `GET` | `/api/chat/conversations/{id}/messages` | User-scoped message history |
| `GET` | `/api/chat/tool-logs` | User-scoped MCP tool audit trace |

---

## Remote MCP Server (`/mcp`)

- **Transport:** Streamable HTTP (`spring.ai.mcp.server.protocol=STREAMABLE`, protocol `2025-03-26`)
- **Authentication:** `Authorization: Bearer <JWT>` (missing/invalid tokens return `401`)
- **Exact 8 registered tools** (all with typed `inputSchema` & null-safe `outputSchema`):
  1. `search_restaurants`
  2. `get_menu`
  3. `add_to_cart`
  4. `view_cart`
  5. `preview_order`
  6. `place_order`
  7. `track_order`
  8. `cancel_order`

---

## Running Tests & M6 Evaluation

Load `.env` into PowerShell and run:

```powershell
mvn -B test
```

To run only the M6 evaluation suite and regenerate `eval/eval-report.json` and `eval/eval-report.md`:

```powershell
mvn -B test -Dtest=TwiggyGenieEvalSuiteTest
```

### Latest Verified Results (`eval/eval-report.md`)

- **Evaluation Mode:** `MOCKED_LLM_REAL_BACKEND_AND_MCP` (deterministic intent routing against real PostgreSQL 17, real `TwiggyGenieMcpTools`, and real Safeguard Engine; LLM text generation mocked so live API spend is `$0.00`).
- **Full Maven Suite:** **`19 / 19 passed` (`BUILD SUCCESS`)**
- **Official intents evaluated:** **`40 / 40`**
- **Task success rate:** **`100.0%`**
- **Constraint violations:** **`0` (`0.0%`)**
- **Average MCP tool calls / intent:** **`2.28`**
- **Average backend latency:** **`31.95 ms`**
- **Extra checks:** **`2 / 2`** (`8/8` catalog prompt injections neutralized; full cart → preview → confirm → track → cancel flow passed)
- **Actual live Gemini API calls / cost:** **`0 calls / $0.00`**
- **Estimated live Gemini 2.5 Flash cost *(estimate only)*:** **`~$0.08888`** for 40 intents (`209,600` est. input tokens / `10,400` est. output tokens)

### Known Limitations
- The official dataset does not include full ingredient lists, so `ingredients_verified` stays `false` and Twiggy Genie explicitly discloses that allergen safety is verified against listed tags only.
- Automated chat & M6 evaluation tests use mocked/deterministic LLM routing to avoid paid API spend; live Gemini tool-calling accuracy should be spot-checked with your API key during demo rehearsal.
- React + Vite frontend (`frontend/`) is the next planned phase.
