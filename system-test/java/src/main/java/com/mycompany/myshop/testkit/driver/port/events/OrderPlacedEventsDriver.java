package com.mycompany.myshop.testkit.driver.port.events;

import java.time.Duration;
import java.util.Optional;

/** Reads the OrderPlaced events shop publishes, as a consumer of the {@code order-placed} topic would. */
public interface OrderPlacedEventsDriver extends AutoCloseable {

    /** Waits up to {@code timeout} for the OrderPlaced event of this order; empty when none arrived in time. */
    Optional<OrderPlacedEvent> awaitOrderPlaced(String orderNumber, Duration timeout);

    @Override
    void close();
}
