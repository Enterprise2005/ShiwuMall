ALTER TABLE commerce_item ADD COLUMN image_snapshot MEDIUMBLOB NULL,ADD COLUMN image_mime VARCHAR(40) NULL;
ALTER TABLE commerce_aftersale ADD COLUMN tracking VARCHAR(100) NULL;
