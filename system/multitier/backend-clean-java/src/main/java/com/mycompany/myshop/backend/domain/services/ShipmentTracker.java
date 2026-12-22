package com.mycompany.myshop.backend.domain.services;

import com.mycompany.myshop.backend.domain.entities.Order;
import com.mycompany.myshop.backend.domain.gateways.CarrierGateway;
import com.mycompany.myshop.backend.domain.repositories.OrderRepository;
import com.mycompany.myshop.backend.domain.values.OrderStatus;
import com.mycompany.myshop.backend.domain.values.ShipmentStatus;

// Follows an order's shipment at the carrier and records the delivery once the carrier reports it. A domain
// service because two use cases need it whole: tracking the order, and viewing its details.
public class ShipmentTracker {

    private final OrderRepository orderRepository;
    private final CarrierGateway carrierGateway;

    public ShipmentTracker(OrderRepository orderRepository, CarrierGateway carrierGateway) {
        this.orderRepository = orderRepository;
        this.carrierGateway = carrierGateway;
    }

    public ShipmentStatus track(Order order) {
        order.requireShipment();
        if (order.getStatus() == OrderStatus.DELIVERED) {
            return ShipmentStatus.DELIVERED;
        }

        var status = carrierGateway.getShipmentStatus(order.getTrackingNumber());
        if (status == ShipmentStatus.DELIVERED) {
            orderRepository.deliverIfShipped(order.getOrderNumber());
        }
        return status;
    }
}
