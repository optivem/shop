package com.mycompany.myshop.backend.usecases.commands.order;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.mycompany.myshop.backend.common.Result;
import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.gateways.CarrierGateway;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.usecases.UseCase;
import com.mycompany.myshop.backend.usecases.UseCaseError;

// Hands a placed order to the carrier and keeps the shipment's tracking number (UC-012). The carrier is
// asked before the order changes, so when it cannot answer the order stays PLACED and the admin can try
// again. An order that cannot be stored as shipped leaves no shipment behind.
public class ShipOrder implements UseCase<ShipOrderRequest, Void> {

    private static final Logger log = LoggerFactory.getLogger(ShipOrder.class);
    private static final String ORDER_ENTITY = "Order";

    private final OrderRepository orderRepository;
    private final CarrierGateway carrierGateway;

    public ShipOrder(OrderRepository orderRepository, CarrierGateway carrierGateway) {
        this.orderRepository = orderRepository;
        this.carrierGateway = carrierGateway;
    }

    @Override
    public Result<Void, UseCaseError> execute(ShipOrderRequest request) {
        var parsed = OrderNumber.parse(request.orderNumber());
        if (!parsed.isOk()) {
            return Result.err(UseCaseError.from(parsed.error()));
        }
        var orderNumber = parsed.value();

        var found = orderRepository.findByOrderNumber(orderNumber);
        if (found.isEmpty()) {
            return Result.err(new UseCaseError.NotFound(ORDER_ENTITY, orderNumber.value()));
        }
        var order = found.get();

        order.requireShippable();
        var shippingVersion = orderRepository.shippingVersion(orderNumber);
        var trackingNumber = carrierGateway.createShipment(orderNumber);
        order.ship(trackingNumber);

        boolean stored;
        try {
            stored = orderRepository.storeShipment(order, shippingVersion);
        } catch (RuntimeException e) {
            releaseShipment(orderNumber, trackingNumber);
            throw e;
        }
        if (!stored) {
            releaseShipment(orderNumber, trackingNumber);
            throw Order.notShippable();
        }
        return Result.ok();
    }

    // A shipment that no shipped order points to is cancelled at the carrier. A concurrent ship of the
    // same order gets the same shipment under the same Idempotency-Key, so one that was stored is kept.
    // Never throws: the caller reports why the order was not stored.
    private void releaseShipment(OrderNumber orderNumber, String trackingNumber) {
        try {
            orderRepository.releaseUnlessShippedWith(orderNumber, trackingNumber,
                    () -> cancelShipment(orderNumber, trackingNumber));
        } catch (RuntimeException e) {
            log.error("Could not release the carrier shipment {} of order {}; it may still be active",
                    trackingNumber, orderNumber.value(), e);
        }
    }

    // A failure is only logged, so the version still moves on: a cancel that timed out may have happened.
    private void cancelShipment(OrderNumber orderNumber, String trackingNumber) {
        try {
            carrierGateway.cancelShipment(trackingNumber);
        } catch (RuntimeException e) {
            log.error("Could not cancel the carrier shipment {} of order {}; it may still be active",
                    trackingNumber, orderNumber.value(), e);
        }
    }
}
