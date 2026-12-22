import { Injectable, Logger } from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { Repository } from 'typeorm';
import { CarrierShipmentStatus } from '../dtos/external/carrier-shipment-response.dto';
import { TrackOrderResponse } from '../dtos/track-order-response.dto';
import { OrderStatus } from '../entities/order-status.enum';
import { Order } from '../entities/order.entity';
import { CarrierUnavailableException } from '../exceptions/carrier-unavailable.exception';
import { ValidationException } from '../exceptions/validation.exception';
import { CarrierGateway } from './external/carrier.gateway';

/**
 * Asks the carrier where a shipped order is, whenever the order is viewed or tracked, and moves the
 * order to DELIVERED once the carrier reports the delivery (UC-015).
 */
@Injectable()
export class ShipmentTracker {
  private readonly logger = new Logger(ShipmentTracker.name);

  constructor(
    @InjectRepository(Order)
    private readonly orderRepository: Repository<Order>,
    private readonly carrierGateway: CarrierGateway,
  ) {}

  /**
   * Where the order's shipment is. An order that was never shipped has none, and neither has one that
   * an admin marked delivered by hand. The carrier not answering is a CarrierUnavailableException.
   */
  async track(order: Order): Promise<TrackOrderResponse> {
    const { trackingNumber, status } = order;
    if (
      !trackingNumber ||
      (status !== OrderStatus.SHIPPED && status !== OrderStatus.DELIVERED)
    ) {
      throw new ValidationException('Order has no shipment to track');
    }

    const response = new TrackOrderResponse();
    response.trackingNumber = trackingNumber;
    response.status =
      status === OrderStatus.DELIVERED
        ? CarrierShipmentStatus.DELIVERED
        : await this.pollCarrier(order, trackingNumber);
    return response;
  }

  /**
   * The status to show with the order's details. The order itself is known without the carrier, so when
   * the carrier does not answer the details still show, with the status as stored.
   */
  async currentStatus(order: Order): Promise<OrderStatus> {
    if (order.status !== OrderStatus.SHIPPED) {
      return order.status;
    }
    try {
      const { status } = await this.track(order);
      return status === CarrierShipmentStatus.DELIVERED
        ? OrderStatus.DELIVERED
        : OrderStatus.SHIPPED;
    } catch (error) {
      if (!(error instanceof CarrierUnavailableException)) {
        throw error;
      }
      this.logger.warn(
        `Order ${order.orderNumber}: the carrier is unavailable, showing the stored status. ${error.message}`,
      );
      return order.status;
    }
  }

  private async pollCarrier(
    order: Order,
    trackingNumber: string,
  ): Promise<CarrierShipmentStatus> {
    const { status } = await this.carrierGateway.getShipment(trackingNumber);
    if (status === CarrierShipmentStatus.DELIVERED) {
      // One conditional UPDATE instead of a version check: two views of the same order can both learn
      // of the delivery, and neither may fail on it. No row updated means the other view recorded it
      // first. It still moves the version on, so a write that read the order before the delivery
      // conflicts as usual.
      await this.orderRepository.update(
        { id: order.id, status: OrderStatus.SHIPPED },
        { status: OrderStatus.DELIVERED, version: () => 'version + 1' },
      );
    }
    return status;
  }
}
