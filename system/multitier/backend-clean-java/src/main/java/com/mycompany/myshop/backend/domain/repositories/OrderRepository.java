package com.mycompany.myshop.backend.domain.repositories;

import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.domain.values.Sku;

import java.time.Instant;
import java.util.Optional;

public interface OrderRepository {

    // `add` and `update` rather than one `save`, because no caller has ever been unsure which it
    // meant: PlaceOrder has just minted an order number that cannot already exist, and CancelOrder
    // and DeliverOrder are holding a row they just read. A single `save` threw that knowledge away
    // and paid the database to work it out again -- one wasted SELECT per write, on the hot path.
    void add(Order order);

    // Stores a placed order's transition, but only if it is still placed in the store; false means it is
    // not, and nothing was written. Another request can change the order between the read and this write,
    // most easily while the carrier is asked for a shipment.
    boolean update(Order order);

    // Moves the order from shipped to delivered in one step, or does nothing when it is no longer shipped.
    // Two views of the same order can both learn of the delivery, and the second has nothing left to do.
    void deliverIfShipped(OrderNumber orderNumber);

    Optional<Order> findByOrderNumber(OrderNumber orderNumber);

    // How often a shipment of the order has been given up. Read before the carrier is asked.
    long shippingVersion(OrderNumber orderNumber);

    // As `update`, and also nothing is written when a shipment of the order has been given up since
    // `shippingVersion` was read: the one being stored may be the cancelled one.
    boolean storeShipment(Order order, long shippingVersion);

    // Unless the order is stored with this shipment, moves its shipping version on and runs `cancel`
    // while the order is locked, in one transaction. Throws, without running `cancel`, when the order
    // cannot be locked or read.
    void releaseUnlessShippedWith(OrderNumber orderNumber, String trackingNumber, Runnable cancel);

    Optional<Order> findShippedByOrderNumber(OrderNumber orderNumber);

    int cancelOutstandingForSku(Sku sku);

    int deliverPlacedOlderThan(Instant cutoff);
}
