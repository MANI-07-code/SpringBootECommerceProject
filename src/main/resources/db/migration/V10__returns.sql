CREATE TABLE merchandise_return (
 return_id BIGINT AUTO_INCREMENT PRIMARY KEY,
 order_id BIGINT NOT NULL, product_id BIGINT NOT NULL, units INT NOT NULL CHECK(units>0),
 request_key VARCHAR(80) NOT NULL, reason VARCHAR(500) NOT NULL,
 state VARCHAR(20) NOT NULL, created_ms BIGINT NOT NULL, restocked BOOLEAN NOT NULL DEFAULT FALSE,
 UNIQUE(order_id,request_key), FOREIGN KEY(order_id) REFERENCES orders(order_id),
 FOREIGN KEY(product_id) REFERENCES products(product_id)
);
CREATE TABLE return_refund (
 return_id BIGINT PRIMARY KEY, receipt CHAR(36) NOT NULL UNIQUE, amount DECIMAL(38,2) NOT NULL CHECK(amount>=0),
 state VARCHAR(24) NOT NULL, attempts INT NOT NULL DEFAULT 0, due BIGINT NOT NULL DEFAULT 0,
 provider_id VARCHAR(100) UNIQUE, FOREIGN KEY(return_id) REFERENCES merchandise_return(return_id)
);
CREATE INDEX return_jobs ON return_refund(state,due);
CREATE INDEX order_summary ON orders(order_date,order_status);
CREATE INDEX product_stock ON products(quantity,product_id);
