-- Ship Order (UC-012 BR-1): the carrier's tracking number for the order's shipment, which the order
-- details show. NULL until the order is shipped.
--
-- Additive only: a nullable column that previous app versions never read or write -- rollback-safe by
-- construction.
ALTER TABLE orders ADD COLUMN tracking_number VARCHAR(255) NULL;
