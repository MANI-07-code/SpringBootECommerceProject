CREATE TABLE outbox (
 seq BIGINT AUTO_INCREMENT PRIMARY KEY, event_id CHAR(36) NOT NULL UNIQUE,
 order_id BIGINT NOT NULL, event_type VARCHAR(48) NOT NULL, occurred BIGINT NOT NULL,
 state VARCHAR(16) NOT NULL, attempts INT NOT NULL, due BIGINT NOT NULL, lease CHAR(36),
 FOREIGN KEY(order_id) REFERENCES orders(order_id)
);
CREATE INDEX outbox_ready ON outbox(state,due);
CREATE INDEX outbox_order ON outbox(order_id,seq,state);
CREATE TABLE processed_event (
 event_id CHAR(36) PRIMARY KEY, processed BIGINT NOT NULL
);
CREATE TABLE notification (
 event_id CHAR(36) PRIMARY KEY, order_id BIGINT NOT NULL, event_type VARCHAR(48) NOT NULL,
 state VARCHAR(16) NOT NULL, attempts INT NOT NULL, due BIGINT NOT NULL, lease CHAR(36),
 FOREIGN KEY(order_id) REFERENCES orders(order_id)
);
CREATE INDEX mail_ready ON notification(state,due);
CREATE TABLE order_history (
 seq BIGINT AUTO_INCREMENT PRIMARY KEY, order_id BIGINT NOT NULL, status VARCHAR(32) NOT NULL,
 actor VARCHAR(64) NOT NULL, occurred BIGINT NOT NULL,
 FOREIGN KEY(order_id) REFERENCES orders(order_id)
);
CREATE INDEX history_order ON order_history(order_id,seq);
