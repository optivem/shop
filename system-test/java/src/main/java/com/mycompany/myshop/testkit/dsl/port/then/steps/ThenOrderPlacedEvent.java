package com.mycompany.myshop.testkit.dsl.port.then.steps;

/** The OrderPlaced event of the order the executed operation placed. */
public interface ThenOrderPlacedEvent {

    /** The event, carrying the order number, is published on the order-placed topic. */
    ThenOrderPlacedEvent isPublished();
}
