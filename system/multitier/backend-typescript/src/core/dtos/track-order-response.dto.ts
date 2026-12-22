import type { CarrierShipmentStatus } from './external/carrier-shipment-response.dto';

/** Where an order's shipment is: the carrier's tracking number and the shipment status. */
export class TrackOrderResponse {
  trackingNumber!: string;
  status!: CarrierShipmentStatus;
}
