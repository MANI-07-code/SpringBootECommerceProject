CREATE TABLE wishlist (
 user_id BIGINT NOT NULL, product_id BIGINT NOT NULL,
 PRIMARY KEY(user_id,product_id),
 FOREIGN KEY(user_id) REFERENCES users(user_id),
 FOREIGN KEY(product_id) REFERENCES products(product_id) ON DELETE CASCADE
);
CREATE TABLE product_review (
 review_id BIGINT AUTO_INCREMENT PRIMARY KEY,
 user_id BIGINT NOT NULL, product_id BIGINT NOT NULL,
 rating INT NOT NULL CHECK (rating BETWEEN 1 AND 5),
 comment_text VARCHAR(1000) NOT NULL,
 visible BOOLEAN NOT NULL DEFAULT TRUE,
 UNIQUE(user_id,product_id),
 FOREIGN KEY(user_id) REFERENCES users(user_id),
 FOREIGN KEY(product_id) REFERENCES products(product_id)
);
CREATE INDEX review_listing ON product_review(product_id,visible,review_id);
