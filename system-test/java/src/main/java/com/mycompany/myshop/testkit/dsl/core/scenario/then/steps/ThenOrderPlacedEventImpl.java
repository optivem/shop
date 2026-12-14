package com.mycompany.myshop.testkit.dsl.core.scenario.then.steps;

import com.mycompany.myshop.testkit.dsl.core.scenario.ExecutionResultContext;
import com.mycompany.myshop.testkit.dsl.core.usecase.UseCaseDsl;
import com.mycompany.myshop.testkit.dsl.port.then.steps.ThenOrderPlacedEvent;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

public class ThenOrderPlacedEventImpl implements ThenOrderPlacedEvent {
    // The relay polls the outbox every 2s and retries a failed send with backoff; 30s leaves room for both.
    static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final UseCaseDsl app;
    private final ExecutionResultContext executionResult;

    public ThenOrderPlacedEventImpl(UseCaseDsl app, ExecutionResultContext executionResult) {
        this.app = app;
        this.executionResult = executionResult;
    }

    @Override
    public ThenOrderPlacedEventImpl isPublished() {
        var orderNumber = executionResult.getOrderNumber();
        if (orderNumber == null) {
            throw new IllegalStateException("Cannot verify the OrderPlaced event: no order number available from the executed operation");
        }
        var event = app.orderPlacedEvents().awaitOrderPlaced(orderNumber, TIMEOUT);
        assertThat(event)
                .as("OrderPlaced event for order %s on the order-placed topic within %s", orderNumber, TIMEOUT)
                .isPresent();
        assertThat(event.get().eventType()).isEqualTo("OrderPlaced");
        assertThat(event.get().orderNumber()).isEqualTo(orderNumber);
        return this;
    }
}
