CREATE DATABASE shop_app;
CREATE DATABASE shop_upgrade;
CREATE DATABASE shop_v6;
GRANT ALL ON `shop\_v6`.* TO 'shop_it'@'%';
GRANT ALL ON `shop\_app`.* TO 'shop_it'@'%';
GRANT ALL ON `shop\_upgrade`.* TO 'shop_it'@'%';
