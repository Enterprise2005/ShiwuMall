ALTER TABLE commerce_cart ADD COLUMN quoted_price DECIMAL(12,2) NULL;
UPDATE commerce_cart c JOIN catalog_sku s ON s.id=c.sku_id SET c.quoted_price=s.price WHERE c.quoted_price IS NULL;
