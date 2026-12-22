package com.mycompany.myshop.backend.core.services;

import com.mycompany.myshop.backend.core.dtos.TrackOrderResponse;
import com.mycompany.myshop.backend.core.dtos.external.CarrierShipmentStatus;
import com.mycompany.myshop.backend.core.entities.Order;
import com.mycompany.myshop.backend.core.entities.OrderStatus;
import com.mycompany.myshop.backend.core.exceptions.CarrierUnavailableException;
import com.mycompany.myshop.backend.core.exceptions.ValidationException;
import com.mycompany.myshop.backend.core.repositories.OrderRepository;
import com.mycompany.myshop.backend.core.services.external.CarrierGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Asks the carrier where a shipped order is, whenever the order is viewed or tracked, and moves the
 * order to DELIVERED once the carrier reports the delivery (UC-015).
 */
@Service
public class ShipmentTracker {

    private static final Logger log = LoggerFactory.getLogger(ShipmentTracker.class);

    private final OrderRepository orderRepository;
    private final CarrierGateway carrierGateway;

    public ShipmentTracker(OrderRepository orderRepository, CarrierGateway carrierGateway) {
        this.orderRepository = orderRepository;
        this.carrierGateway = carrierGateway;
    }

    /**
     * Where the order's shipment is. An order that was never shipped has none, and neither has one that
     * an admin marked delivered by hand. The carrier not answering is a {@link CarrierUnavailableException}.
     */
    public TrackOrderResponse track(Order order) {
        if (order.getTrackingNumber() == null
                || order.getStatus() != OrderStatus.SHIPPED && order.getStatus() != OrderStatus.DELIVERED) {
            throw new ValidationException("Order has no shipment to track");
        }

        var status = order.getStatus() == OrderStatus.DELIVERED ? CarrierShipmentStatus.DELIVERED : pollCarrier(order);
        return new TrackOrderResponse(order.getTrackingNumber(), status);
    }

    /**
     * The status to show with a shipped order's details. The order itself is known without the carrier, so when
     * the carrier does not answer the details still show, with the status as stored.
     */
    public OrderStatus statusOfShipped(Order order) {
        try {
            return pollCarrier(order) == CarrierShipmentStatus.DELIVERED ? OrderStatus.DELIVERED : OrderStatus.SHIPPED;
        } catch (CarrierUnavailableException e) {
            log.warn("Order {}: the carrier is unavailable, showing the stored status", order.getOrderNumber(), e);
            return OrderStatus.SHIPPED;
        }
    }

    private CarrierShipmentStatus pollCarrier(Order order) {
        var status = carrierGateway.getShipment(order.getTrackingNumber()).getStatus();
        if (status == CarrierShipmentStatus.DELIVERED) {
            // No row updated means a concurrent view recorded the delivery first: the answer is the same.
            orderRepository.deliverIfShipped(order.getOrderNumber());
        }
        return status;
    }
}
