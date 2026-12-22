package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.common.Result;
import com.mycompany.myshop.backend.domain.gateways.CarrierGatewayException;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.services.ShipmentTracker;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.usecases.UseCase;
import com.mycompany.myshop.backend.usecases.UseCaseError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Brings a shipped order up to date with the carrier just before its details are viewed. The view itself is
// a pure query and may not change anything, so this is a command of its own that runs first.
//
// It refuses nothing. Without a shipped order this caller may see there is nothing to ask, and it is the
// view that says "not found". When the carrier does not answer, the details still show, with the status as
// stored; only tracking the shipment needs the carrier.
public class PollDelivery implements UseCase<PollDeliveryRequest, Void> {

    private static final Logger log = LoggerFactory.getLogger(PollDelivery.class);

    private final OrderRepository orderRepository;
    private final ShipmentTracker shipmentTracker;

    public PollDelivery(OrderRepository orderRepository, ShipmentTracker shipmentTracker) {
        this.orderRepository = orderRepository;
        this.shipmentTracker = shipmentTracker;
    }

    @Override
    public Result<Void, UseCaseError> execute(PollDeliveryRequest request) {
        var shipped = OrderNumber.parse(request.orderNumber())
                .toOptional()
                .flatMap(orderRepository::findShippedByOrderNumber)
                .filter(order -> request.caller().mayAccess(order.getOwner()));
        if (shipped.isEmpty()) {
            return Result.ok();
        }

        try {
            shipmentTracker.track(shipped.get());
        } catch (CarrierGatewayException e) {
            log.warn("Order {}: the carrier is unavailable, showing the stored status", request.orderNumber(), e);
        }
        return Result.ok();
    }
}
