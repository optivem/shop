-- Payment at checkout (UC-001 BR-13): the payment provider's reference for the payment taken when the
-- order was placed, which the order details show. NULL for orders placed before this migration and
-- for a free order (nothing to pay).
--
-- Additive only: a nullable column that previous app versions never read or write -- rollback-safe by
-- construction.
ALTER TABLE orders ADD COLUMN payment_reference VARCHAR(255) NULL;
