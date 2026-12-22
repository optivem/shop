package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.common.Result;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.services.ShipmentTracker;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.usecases.UseCase;
import com.mycompany.myshop.backend.usecases.UseCaseError;

// Where an order's shipment is now, as the carrier reports it (UC-015). A command although it answers a
// GET: a delivery the carrier reports moves the order to DELIVERED.
public class TrackOrder implements UseCase<TrackOrderRequest, TrackOrderResponse> {

    private static final String ORDER_ENTITY = "Order";

    private final OrderRepository orderRepository;
    private final ShipmentTracker shipmentTracker;

    public TrackOrder(OrderRepository orderRepository, ShipmentTracker shipmentTracker) {
        this.orderRepository = orderRepository;
        this.shipmentTracker = shipmentTracker;
    }

    @Override
    public Result<TrackOrderResponse, UseCaseError> execute(TrackOrderRequest request) {
        var found = OrderNumber.parse(request.orderNumber())
                .toOptional()
                .flatMap(orderRepository::findByOrderNumber)
                // Another customer's order is reported as not found, so its existence is not revealed.
                .filter(order -> request.caller().mayAccess(order.getOwner()));
        if (found.isEmpty()) {
            return Result.err(new UseCaseError.NotFound(ORDER_ENTITY, request.orderNumber()));
        }
        var order = found.get();

        var status = shipmentTracker.track(order);
        return Result.ok(new TrackOrderResponse(order.getTrackingNumber(), status.name()));
    }
}
