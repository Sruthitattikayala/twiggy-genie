-- Additional restaurant fields
ALTER TABLE restaurants
    ADD COLUMN city VARCHAR(100),
ADD COLUMN latitude NUMERIC(10, 6),
ADD COLUMN longitude NUMERIC(10, 6),
ADD COLUMN open_hours VARCHAR(50),
ADD COLUMN price_band INT;

-- Additional dish fields
ALTER TABLE menu_items
    ADD COLUMN jain_friendly BOOLEAN NOT NULL DEFAULT FALSE,
ADD COLUMN spice_level INT,
ADD COLUMN prep_minutes INT,
ADD COLUMN rating NUMERIC(3, 2);