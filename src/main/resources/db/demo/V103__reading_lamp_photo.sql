-- Refine the lamp photo to a clear yellow reading light; retain the old asset for historical snapshots.
UPDATE catalog_product SET image_path='/products/reading-lamp-yellow.jpg' WHERE image_path='/products/reading-lamp.jpg' AND name='日光桌面阅读台灯';
UPDATE catalog_sku s JOIN catalog_product p ON p.id=s.product_id SET s.name='暖黄桌面款',s.specs=JSON_OBJECT('颜色','暖黄','场景','桌面阅读') WHERE p.image_path='/products/reading-lamp-yellow.jpg' AND s.name='白色桌面款';
