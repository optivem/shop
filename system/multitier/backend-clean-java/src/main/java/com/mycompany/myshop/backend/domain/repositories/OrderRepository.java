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

    // Whether the order is stored with this shipment, as the store has it now.
    boolean isShippedWith(OrderNumber orderNumber, String trackingNumber);

    Optional<Order> findShippedByOrderNumber(OrderNumber orderNumber);

    int cancelOutstandingForSku(Sku sku);

    int deliverPlacedOlderThan(Instant cutoff);
}
