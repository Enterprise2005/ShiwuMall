-- 在 MySQL Workbench 中以管理员身份执行；先将两个占位密码替换为不同的随机密码。
-- 只创建独立库，不删除、不清空任何已有库；同名用户存在时 CREATE USER 会拒绝执行。
CREATE DATABASE IF NOT EXISTS shiwu_mall CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shiwu_mall_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'shiwu_mall'@'localhost' IDENTIFIED BY 'REPLACE_WITH_APP_PASSWORD';
CREATE USER 'shiwu_mall_test'@'localhost' IDENTIFIED BY 'REPLACE_WITH_TEST_PASSWORD';
GRANT ALL PRIVILEGES ON shiwu_mall.* TO 'shiwu_mall'@'localhost';
GRANT ALL PRIVILEGES ON shiwu_mall_test.* TO 'shiwu_mall_test'@'localhost';
