
ALTER TABLE cart_items
    ADD COLUMN recipient_type VARCHAR(10) NOT NULL DEFAULT 'SELF'
        CHECK (recipient_type IN ('SELF', 'OTHER'));

ALTER TABLE order_items
    ADD COLUMN recipient_type VARCHAR(10) NOT NULL DEFAULT 'SELF'
        CHECK (recipient_type IN ('SELF', 'OTHER'));

ALTER TABLE cart_items
DROP CONSTRAINT IF EXISTS cart_items_cart_id_menu_item_id_key;

ALTER TABLE cart_items
    ADD CONSTRAINT uq_cart_items_cart_dish_recipient
        UNIQUE (cart_id, menu_item_id, recipient_type);
