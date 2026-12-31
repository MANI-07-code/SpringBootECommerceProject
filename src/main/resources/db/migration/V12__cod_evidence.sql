CREATE TABLE cod_evidence (
 entry_id BIGINT AUTO_INCREMENT PRIMARY KEY,
 order_id BIGINT NOT NULL,
 return_id BIGINT UNIQUE,
 entry_kind VARCHAR(12) NOT NULL,
 evidence_ref VARCHAR(80) NOT NULL UNIQUE,
 amount DECIMAL(38,2) NOT NULL CHECK(amount>0),
 actor_id BIGINT NOT NULL,
 recorded_ms BIGINT NOT NULL,
 collection_order BIGINT UNIQUE,
 FOREIGN KEY(order_id) REFERENCES orders(order_id),
 FOREIGN KEY(collection_order) REFERENCES orders(order_id),
 FOREIGN KEY(return_id) REFERENCES merchandise_return(return_id),
 FOREIGN KEY(actor_id) REFERENCES users(user_id),
 CHECK ((entry_kind='COLLECTED' AND return_id IS NULL AND collection_order IS NOT NULL AND collection_order=order_id)
     OR (entry_kind='REFUND' AND return_id IS NOT NULL AND collection_order IS NULL))
);
