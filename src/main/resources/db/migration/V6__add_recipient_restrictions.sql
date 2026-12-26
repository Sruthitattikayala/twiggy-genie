ALTER TABLE cart_items
    ADD COLUMN recipient_diet VARCHAR(20),
    ADD COLUMN recipient_allergens TEXT[] NOT NULL DEFAULT '{}';

ALTER TABLE order_items
    ADD COLUMN recipient_diet VARCHAR(20),
    ADD COLUMN recipient_allergens TEXT[] NOT NULL DEFAULT '{}';

ALTER TABLE cart_items
    ADD CONSTRAINT chk_cart_recipient_diet
    CHECK (
        recipient_diet IS NULL
        OR recipient_diet IN ('veg', 'jain', 'eggetarian', 'nonveg')
    );

ALTER TABLE order_items
    ADD CONSTRAINT chk_order_recipient_diet
    CHECK (
        recipient_diet IS NULL
        OR recipient_diet IN ('veg', 'jain', 'eggetarian', 'nonveg')
    );
