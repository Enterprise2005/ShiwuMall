INSERT INTO catalog_category(name) VALUES ('精选好物');
INSERT INTO catalog_product(category_id,name,description,enabled) VALUES(1,'简约随行保温杯','304 不锈钢内胆，日常通勤轻便随行。',TRUE),(1,'桌面阅读灯','柔和照明，让阅读更加舒适。',TRUE);
INSERT INTO catalog_sku(product_id,name,specs,price,stock) VALUES(1,'雾白 500ml','{"颜色":"雾白","容量":"500ml"}',89,100),(2,'暖白标准款','{"颜色":"暖白"}',129,60);
UPDATE catalog_product SET image_path='/demo/cup.svg' WHERE id=1;
UPDATE catalog_product SET image_path='/demo/lamp.svg' WHERE id=2;
INSERT INTO catalog_category(name) VALUES ('居家日用'),('阅读文具'),('出行随身');
INSERT INTO catalog_product(category_id,name,description,enabled,image_path) VALUES
(2,'棉麻收纳篮','柔软棉麻材质，为桌面和床边留出整洁空间。商品图为示意插画。',TRUE,'/demo/basket.svg'),
(3,'留白横线笔记本','米白内页与简洁封面，记录日常灵感。商品图为示意插画。',TRUE,'/demo/notebook.svg'),
(4,'轻量帆布托特包','开放式主仓与宽肩带，适合日常通勤。商品图为示意插画。',TRUE,'/demo/tote.svg'),
(2,'陶瓷手作马克杯','温润釉面，适合晨间咖啡与午后茶饮。商品图为示意插画。',TRUE,'/demo/mug.svg'),
(3,'原木阅读书架','桌面支撑设计，适合阅读和资料整理。商品图为示意插画。',TRUE,'/demo/stand.svg'),
(4,'折叠晴雨伞','便于随身携带，应对日常晴雨天气。商品图为示意插画。',TRUE,'/demo/umbrella.svg');
INSERT INTO catalog_sku(product_id,name,specs,price,stock) VALUES
(3,'自然色中号','{"颜色":"自然色","尺寸":"中号"}',49,80),
(4,'米白 A5','{"颜色":"米白","尺寸":"A5"}',29,120),
(5,'本白标准款','{"颜色":"本白"}',69,90),
(6,'奶油白 350ml','{"颜色":"奶油白","容量":"350ml"}',59,70),
(7,'原木标准款','{"颜色":"原木"}',79,50),
(8,'墨绿三折','{"颜色":"墨绿","规格":"三折"}',99,60);
