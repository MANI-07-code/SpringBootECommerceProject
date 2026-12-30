ALTER TABLE order_items ADD COLUMN seller_verified BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE capture_evidence (
 order_id BIGINT PRIMARY KEY, payment_id BIGINT NOT NULL UNIQUE,
 reference_id VARCHAR(255) NOT NULL UNIQUE, link_id VARCHAR(255) NOT NULL UNIQUE,
 dispatched BOOLEAN NOT NULL DEFAULT FALSE,
 provider_payment VARCHAR(100) NOT NULL UNIQUE, amount DECIMAL(38,2) NOT NULL,
 FOREIGN KEY(order_id) REFERENCES orders(order_id), FOREIGN KEY(payment_id) REFERENCES payments(payment_id),
 CHECK (amount > 0)
);

CREATE TABLE reconciliation_audit (
 seq BIGINT AUTO_INCREMENT PRIMARY KEY, order_id BIGINT NOT NULL,
 action_code VARCHAR(64) NOT NULL, occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(order_id) REFERENCES orders(order_id)
);
CREATE INDEX review_by_order ON reconciliation_audit(order_id,seq);
INSERT INTO reconciliation_audit(order_id,action_code)
 SELECT order_id,'LEGACY_REFUND_REVIEW' FROM refund_request WHERE state IN ('REQUESTED','CHECKING');
UPDATE refund_request SET state='MANUAL' WHERE state IN ('REQUESTED','CHECKING');
