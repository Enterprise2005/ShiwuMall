ALTER TABLE catalog_product ADD COLUMN image_path VARCHAR(200) NULL;
ALTER TABLE catalog_image ADD COLUMN sort_order INT NOT NULL DEFAULT 0;
