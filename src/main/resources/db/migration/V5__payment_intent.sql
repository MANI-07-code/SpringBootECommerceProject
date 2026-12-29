CREATE TABLE payment_intent (
 order_id BIGINT PRIMARY KEY, reference_id VARCHAR(255) NOT NULL UNIQUE, amount DECIMAL(38,2) NOT NULL,
 state VARCHAR(20) NOT NULL, attempts INT NOT NULL, due BIGINT NOT NULL, provider_payment VARCHAR(100) UNIQUE,
 FOREIGN KEY(order_id) REFERENCES orders(order_id), CHECK(amount>0)
);
CREATE INDEX intent_due ON payment_intent(state,due);
INSERT INTO payment_intent(order_id,reference_id,amount,state,attempts,due)
 SELECT o.order_id,p.reference_id,o.total_amount,
 CASE WHEN o.order_status='PAYMENT_PENDING' THEN 'WAITING' ELSE 'CLOSED' END,0,0
 FROM orders o JOIN payments p ON p.payment_id=o.payment_id
 WHERE p.payment_method='RAZORPAY' AND p.reference_id IS NOT NULL;
