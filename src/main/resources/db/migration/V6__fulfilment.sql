ALTER TABLE order_items ADD COLUMN seller_snapshot BIGINT;
UPDATE order_items SET seller_snapshot=(SELECT seller_id FROM products WHERE products.product_id=order_items.product_id);
CREATE TABLE refund_request (
 order_id BIGINT PRIMARY KEY, receipt CHAR(36) NOT NULL UNIQUE, amount DECIMAL(38,2) NOT NULL,
 provider_id VARCHAR(100) UNIQUE, state VARCHAR(20) NOT NULL, due BIGINT NOT NULL, attempts INT NOT NULL,
 FOREIGN KEY(order_id) REFERENCES orders(order_id), CHECK(amount>0)
);
CREATE INDEX refund_ready ON refund_request(state,due);
