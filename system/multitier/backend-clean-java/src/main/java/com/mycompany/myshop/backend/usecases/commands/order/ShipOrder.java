package com.mycompany.myshop.backend.usecases.commands.order;

import com.mycompany.myshop.backend.common.Result;
import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.gateways.CarrierGateway;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.values.OrderNumber;
import com.mycompany.myshop.backend.usecases.UseCase;
import com.mycompany.myshop.backend.usecases.UseCaseError;

// Hands a placed order to the carrier and keeps the shipment's tracking number (UC-012). The carrier is
// asked before the order changes, so when it cannot answer the order stays PLACED and the admin can try
// again.
public class ShipOrder implements UseCase<ShipOrderRequest, Void> {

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
        order.ship(carrierGateway.createShipment(orderNumber));

        if (!orderRepository.tryShip(order)) {
            throw Order.notShippable();
        }
        return Result.ok();
    }
}
