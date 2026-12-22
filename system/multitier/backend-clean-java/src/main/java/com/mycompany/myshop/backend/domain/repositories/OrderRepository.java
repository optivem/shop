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

    void update(Order order);

    // Stores a shipped order, but only if it is still placed in the store; false means it is not. The
    // carrier is asked between the read and this write, long enough for the order to be cancelled.
    boolean tryShip(Order order);

    // Moves the order from shipped to delivered in one step, or does nothing when it is no longer shipped.
    // Two views of the same order can both learn of the delivery, and the second has nothing left to do.
    void deliverIfShipped(OrderNumber orderNumber);

    Optional<Order> findByOrderNumber(OrderNumber orderNumber);

    Optional<Order> findShippedByOrderNumber(OrderNumber orderNumber);

    int cancelOutstandingForSku(Sku sku);

    int deliverPlacedOlderThan(Instant cutoff);
}
