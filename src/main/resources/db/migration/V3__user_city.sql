-- Add city to user_preferences so profiles and POST /api/eval/token persist user city
ALTER TABLE user_preferences
    ADD COLUMN city VARCHAR(100);
