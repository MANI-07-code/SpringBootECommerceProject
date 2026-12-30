ALTER TABLE products ADD CONSTRAINT stock_nonnegative CHECK (quantity >= 0);
ALTER TABLE products ADD CONSTRAINT valid_price CHECK (price > 0 AND discount >= 0 AND discount < 100 AND special_price > 0);
ALTER TABLE cart_items ADD CONSTRAINT cart_positive CHECK (quantity > 0);
ALTER TABLE order_items ADD CONSTRAINT line_positive CHECK (quantity > 0);
CREATE INDEX orders_owner ON orders(email,order_id);
CREATE UNIQUE INDEX payment_reference ON payments(reference_id);
