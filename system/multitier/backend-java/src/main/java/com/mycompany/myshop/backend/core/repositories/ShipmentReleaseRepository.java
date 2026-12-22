package com.mycompany.myshop.backend.core.repositories;

/** The part of {@link OrderRepository} that gives up a carrier shipment no shipped order points to. */
public interface ShipmentReleaseRepository {

    /**
     * Unless the order is stored with this shipment, moves its version on and runs {@code cancel} while
     * the order's row is locked, in a transaction of its own. A ship that loaded the order earlier then
     * fails the version check, so it cannot store the shipment being cancelled. Throws, without running
     * {@code cancel}, when the row cannot be locked or read.
     */
    void releaseUnlessShippedWith(String orderNumber, String trackingNumber, Runnable cancel);
}
