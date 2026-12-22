import type { Result } from '../../../../common/result.js';
import type { CarrierErrorResponse } from './dtos/errors/CarrierErrorResponse.js';
import type { CreateShipmentRequest } from './dtos/CreateShipmentRequest.js';
import type { ShipmentResponse } from './dtos/ShipmentResponse.js';

export interface CarrierDriver {
  goToCarrier(): Promise<Result<void, CarrierErrorResponse>>;
  createShipment(request: CreateShipmentRequest): Promise<Result<ShipmentResponse, CarrierErrorResponse>>;
  getShipment(trackingNumber: string): Promise<Result<ShipmentResponse, CarrierErrorResponse>>;
  /** The next shipment created gets this tracking number. The real carrier numbers its own shipments, so it does nothing there. */
  returnsShipmentCreated(trackingNumber: string): Promise<Result<void, CarrierErrorResponse>>;
  /**
   * The shipment created for this order gets this tracking number and is IN_TRANSIT; other orders' shipments are not
   * affected. The real carrier numbers its own shipments, so it does nothing there.
   */
  returnsShipmentCreatedFor(orderNumber: string, trackingNumber: string): Promise<Result<void, CarrierErrorResponse>>;
  /** Creating a shipment fails as the carrier being unavailable. The real carrier can't be made unavailable, so it does nothing there. */
  returnsUnavailable(): Promise<Result<void, CarrierErrorResponse>>;
  /** The shipment is reported with this status (IN_TRANSIT or DELIVERED). The real carrier starts IN_TRANSIT and is told when it is delivered. */
  returnsShipmentStatus(trackingNumber: string, status: string): Promise<Result<void, CarrierErrorResponse>>;
  close(): Promise<void>;
}
