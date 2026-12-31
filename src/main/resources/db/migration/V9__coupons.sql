CREATE TABLE coupon (
 code VARCHAR(32) PRIMARY KEY,
 kind VARCHAR(10) NOT NULL CHECK (kind IN ('FIXED','PERCENT')),
 magnitude DECIMAL(18,2) NOT NULL CHECK (magnitude>0),
 minimum_total DECIMAL(18,2) NOT NULL CHECK (minimum_total>=0),
 ceiling_amount DECIMAL(18,2) NOT NULL CHECK (ceiling_amount>0),
 expires_ms BIGINT NOT NULL,
 global_limit INT NOT NULL CHECK (global_limit>0),
 customer_limit INT NOT NULL CHECK (customer_limit>0),
 active BOOLEAN NOT NULL DEFAULT TRUE
);
ALTER TABLE orders ADD COLUMN coupon_code VARCHAR(32);
ALTER TABLE orders ADD COLUMN coupon_discount DECIMAL(38,2) NOT NULL DEFAULT 0;
ALTER TABLE orders ADD CONSTRAINT fk_order_coupon FOREIGN KEY(coupon_code) REFERENCES coupon(code);
CREATE INDEX coupon_usage ON orders(coupon_code,email,order_status);
