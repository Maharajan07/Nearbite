-- Phase 2: Media thumbnail URLs and blurred placeholders for vendors and menu items

ALTER TABLE vendors
    ADD COLUMN IF NOT EXISTS logo_blur_data_url TEXT,
    ADD COLUMN IF NOT EXISTS cover_blur_data_url TEXT;

ALTER TABLE menu_items
    ADD COLUMN IF NOT EXISTS image_thumb_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS image_blur_data_url TEXT;
