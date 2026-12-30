CREATE TABLE users (
 user_id BIGINT AUTO_INCREMENT PRIMARY KEY, user_name VARCHAR(20) NOT NULL UNIQUE,
 email VARCHAR(30) NOT NULL UNIQUE, password VARCHAR(120) NOT NULL
);
CREATE TABLE roles (role_id INT AUTO_INCREMENT PRIMARY KEY, role_name VARCHAR(20) NOT NULL UNIQUE);
CREATE TABLE user_role (
 user_id BIGINT NOT NULL, role_id INT NOT NULL, PRIMARY KEY(user_id,role_id),
 FOREIGN KEY(user_id) REFERENCES users(user_id), FOREIGN KEY(role_id) REFERENCES roles(role_id)
);
CREATE TABLE addresses (
 address_id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL,
 street VARCHAR(255) NOT NULL, building VARCHAR(255) NOT NULL, city VARCHAR(255) NOT NULL,
 state VARCHAR(255) NOT NULL, country VARCHAR(255) NOT NULL, pincode VARCHAR(255) NOT NULL,
 FOREIGN KEY(user_id) REFERENCES users(user_id)
);
CREATE TABLE category (category_id BIGINT AUTO_INCREMENT PRIMARY KEY, category_name VARCHAR(255) NOT NULL UNIQUE);
CREATE TABLE products (
 product_id BIGINT AUTO_INCREMENT PRIMARY KEY, product_name VARCHAR(255) NOT NULL,
 description VARCHAR(255) NOT NULL, image VARCHAR(255), quantity INT NOT NULL,
 price DECIMAL(38,2) NOT NULL, discount DECIMAL(38,2) NOT NULL, special_price DECIMAL(38,2) NOT NULL,
 seller_id BIGINT, category_id BIGINT NOT NULL,
 FOREIGN KEY(seller_id) REFERENCES users(user_id), FOREIGN KEY(category_id) REFERENCES category(category_id)
);
CREATE TABLE carts (
 cart_id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL UNIQUE,
 total_price DECIMAL(38,2) NOT NULL, FOREIGN KEY(user_id) REFERENCES users(user_id)
);
CREATE TABLE cart_items (
 cart_item_id BIGINT AUTO_INCREMENT PRIMARY KEY, cart_id BIGINT NOT NULL, product_id BIGINT NOT NULL,
 quantity INT NOT NULL, discount DECIMAL(38,2), product_price DECIMAL(38,2),
 UNIQUE(cart_id,product_id), FOREIGN KEY(cart_id) REFERENCES carts(cart_id),
 FOREIGN KEY(product_id) REFERENCES products(product_id)
);
CREATE TABLE payments (
 payment_id BIGINT AUTO_INCREMENT PRIMARY KEY, payment_method VARCHAR(255) NOT NULL,
 link_id VARCHAR(255) UNIQUE, pg_status VARCHAR(255), checkout_url VARCHAR(255), reference_id VARCHAR(255)
);
CREATE TABLE orders (
 order_id BIGINT AUTO_INCREMENT PRIMARY KEY, request_key VARCHAR(80) NOT NULL,
 email VARCHAR(255) NOT NULL, delivery_address VARCHAR(2048), original_address_id BIGINT,
 payment_id BIGINT NOT NULL UNIQUE, order_date DATE, total_amount DECIMAL(38,2) NOT NULL,
 order_status VARCHAR(255) NOT NULL, UNIQUE(email,request_key),
 FOREIGN KEY(payment_id) REFERENCES payments(payment_id)
);
CREATE TABLE order_items (
 order_item_id BIGINT AUTO_INCREMENT PRIMARY KEY, order_id BIGINT NOT NULL, product_id BIGINT NOT NULL,
 quantity INT NOT NULL, product_name VARCHAR(255), discount DECIMAL(38,2), ordered_product_price DECIMAL(38,2),
 FOREIGN KEY(order_id) REFERENCES orders(order_id), FOREIGN KEY(product_id) REFERENCES products(product_id)
);
