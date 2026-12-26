-- ============================================================================
-- Twiggy Genie — V1 Core Schema (PostgreSQL 17)
-- Enforces competition requirements at the database layer:
--   * Diet types:      veg, jain, eggetarian, nonveg
--   * Order lifecycle: PLACED -> ACCEPTED -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED
--                      (plus CANCELLED when cancellation is permitted)
--   * Safety fail-safe: menu_items.ingredients_verified defaults to FALSE
--   * Safe checkout:    order_confirmation_tokens (expiry, single-use, > ₹2,000 ack)
--
-- Note: restaurants and menu_items include external_id and core columns; we will
-- verify/adjust any dataset-specific fields after inspecting the official
-- 120-restaurant / 3,000-dish README, JSON, and CSV files.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ----------------------------------------------------------------------------
-- Users & Preferences (M1)
-- ----------------------------------------------------------------------------
CREATE TABLE users (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name     VARCHAR(120) NOT NULL,
    email         VARCHAR(180) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(30)  NOT NULL DEFAULT 'USER'
                  CHECK (role IN ('USER', 'ADMIN', 'EVAL')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE user_preferences (
    user_id          UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    delivery_address TEXT,
    diet_type        VARCHAR(20) NOT NULL DEFAULT 'veg'
                     CHECK (diet_type IN ('veg', 'jain', 'eggetarian', 'nonveg')),
    default_budget   NUMERIC(10, 2)
                     CHECK (default_budget IS NULL OR default_budget > 0),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE user_allergens (
    user_id  UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    allergen VARCHAR(50) NOT NULL,
    PRIMARY KEY (user_id, allergen)
);

-- ----------------------------------------------------------------------------
-- Restaurants & Menu Catalog (M2)
-- ----------------------------------------------------------------------------
CREATE TABLE restaurants (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    external_id       VARCHAR(100) UNIQUE,
    name              VARCHAR(200) NOT NULL,
    cuisine           VARCHAR(120) NOT NULL,
    category          VARCHAR(100),
    description       TEXT,
    rating            NUMERIC(3, 2) CHECK (rating IS NULL OR (rating >= 0 AND rating <= 5)),
    base_prep_minutes INT NOT NULL DEFAULT 20 CHECK (base_prep_minutes >= 0),
    distance_km       NUMERIC(6, 2) NOT NULL DEFAULT 2.50 CHECK (distance_km >= 0),
    delivery_fee      NUMERIC(8, 2) NOT NULL DEFAULT 30.00 CHECK (delivery_fee >= 0),
    image_url         TEXT,
    is_open           BOOLEAN NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE menu_items (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    external_id          VARCHAR(100) UNIQUE,
    restaurant_id        UUID NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
    name                 VARCHAR(220) NOT NULL,
    description          TEXT,
    category             VARCHAR(100),
    price                NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    diet_type            VARCHAR(20) NOT NULL
                         CHECK (diet_type IN ('veg', 'jain', 'eggetarian', 'nonveg')),
    ingredients          TEXT,
    ingredients_verified BOOLEAN NOT NULL DEFAULT FALSE,
    image_url            TEXT,
    is_available         BOOLEAN NOT NULL DEFAULT TRUE,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE menu_item_allergens (
    menu_item_id UUID        NOT NULL REFERENCES menu_items(id) ON DELETE CASCADE,
    allergen     VARCHAR(50) NOT NULL,
    PRIMARY KEY (menu_item_id, allergen)
);

CREATE INDEX idx_restaurants_cuisine  ON restaurants (LOWER(cuisine));
CREATE INDEX idx_restaurants_category ON restaurants (LOWER(category));
CREATE INDEX idx_restaurants_rating   ON restaurants (rating DESC);
CREATE INDEX idx_menu_items_rest_id   ON menu_items (restaurant_id);
CREATE INDEX idx_menu_items_diet      ON menu_items (diet_type);
CREATE INDEX idx_menu_items_price     ON menu_items (price);
CREATE INDEX idx_menu_allergens_name  ON menu_item_allergens (LOWER(allergen));

-- ----------------------------------------------------------------------------
-- Carts (one active cart per authenticated user)
-- ----------------------------------------------------------------------------
CREATE TABLE carts (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    restaurant_id UUID REFERENCES restaurants(id) ON DELETE SET NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE cart_items (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    cart_id      UUID NOT NULL REFERENCES carts(id) ON DELETE CASCADE,
    menu_item_id UUID NOT NULL REFERENCES menu_items(id) ON DELETE CASCADE,
    quantity     INT  NOT NULL CHECK (quantity > 0),
    added_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (cart_id, menu_item_id)
);

CREATE INDEX idx_cart_items_cart_id ON cart_items (cart_id);

-- ----------------------------------------------------------------------------
-- Two-Step Order Confirmation Tokens (M4 & M5)
-- ----------------------------------------------------------------------------
CREATE TABLE order_confirmation_tokens (
    token                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    cart_snapshot_hash       VARCHAR(64) NOT NULL,
    subtotal_amount          NUMERIC(10, 2) NOT NULL CHECK (subtotal_amount >= 0),
    delivery_fee             NUMERIC(8, 2)  NOT NULL CHECK (delivery_fee >= 0),
    tax_amount               NUMERIC(10, 2) NOT NULL CHECK (tax_amount >= 0),
    total_amount             NUMERIC(10, 2) NOT NULL CHECK (total_amount >= 0),
    requires_high_value_ack  BOOLEAN NOT NULL DEFAULT FALSE,
    high_value_confirmed     BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at               TIMESTAMPTZ NOT NULL,
    used                     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_confirm_tokens_user ON order_confirmation_tokens (user_id, expires_at);

-- ----------------------------------------------------------------------------
-- Orders & Lifecycle History (M2)
-- ----------------------------------------------------------------------------
CREATE TABLE orders (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number        VARCHAR(32) NOT NULL UNIQUE,
    user_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    restaurant_id       UUID NOT NULL REFERENCES restaurants(id),
    confirmation_token  UUID UNIQUE REFERENCES order_confirmation_tokens(token),
    status              VARCHAR(30) NOT NULL DEFAULT 'PLACED'
                        CHECK (status IN (
                            'PLACED',
                            'ACCEPTED',
                            'PREPARING',
                            'OUT_FOR_DELIVERY',
                            'DELIVERED',
                            'CANCELLED'
                        )),
    delivery_address    TEXT NOT NULL,
    estimated_minutes   INT NOT NULL CHECK (estimated_minutes >= 0),
    subtotal_amount     NUMERIC(10, 2) NOT NULL CHECK (subtotal_amount >= 0),
    delivery_fee        NUMERIC(8, 2)  NOT NULL CHECK (delivery_fee >= 0),
    tax_amount          NUMERIC(10, 2) NOT NULL CHECK (tax_amount >= 0),
    total_amount        NUMERIC(10, 2) NOT NULL CHECK (total_amount >= 0),
    cancellation_reason TEXT,
    placed_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE order_items (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id        UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    menu_item_id    UUID REFERENCES menu_items(id) ON DELETE SET NULL,
    item_name       VARCHAR(220) NOT NULL,
    unit_price      NUMERIC(10, 2) NOT NULL CHECK (unit_price >= 0),
    quantity        INT NOT NULL CHECK (quantity > 0),
    diet_type       VARCHAR(20) NOT NULL
                    CHECK (diet_type IN ('veg', 'jain', 'eggetarian', 'nonveg')),
    allergens_label TEXT
);

CREATE TABLE order_status_history (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id   UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    status     VARCHAR(30) NOT NULL
               CHECK (status IN (
                   'PLACED',
                   'ACCEPTED',
                   'PREPARING',
                   'OUT_FOR_DELIVERY',
                   'DELIVERED',
                   'CANCELLED'
               )),
    note       TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_orders_user_id ON orders (user_id, placed_at DESC);
CREATE INDEX idx_orders_status  ON orders (status);
CREATE INDEX idx_order_items_order_id ON order_items (order_id);
CREATE INDEX idx_order_history_order_id ON order_status_history (order_id, changed_at);

-- ----------------------------------------------------------------------------
-- Conversational Memory & Transparent Tool Execution Trace (M3 & M4)
-- ----------------------------------------------------------------------------
CREATE TABLE chat_messages (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    conversation_id UUID NOT NULL,
    role            VARCHAR(20) NOT NULL CHECK (role IN ('USER', 'ASSISTANT', 'SYSTEM')),
    content         TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE tool_call_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    conversation_id UUID,
    tool_name       VARCHAR(80) NOT NULL,
    arguments_json  TEXT,
    result_summary  TEXT,
    outcome         VARCHAR(30) NOT NULL
                    CHECK (outcome IN ('OK', 'BLOCKED', 'NEEDS_CONFIRMATION', 'ERROR')),
    duration_ms     BIGINT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_chat_messages_conv ON chat_messages (user_id, conversation_id, created_at);
CREATE INDEX idx_tool_logs_user     ON tool_call_logs (user_id, created_at DESC);
