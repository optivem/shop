import type { Result } from '../../../../common/result.js';
import { success } from '../../../../common/result.js';
import type { CarrierErrorResponse } from '../../../port/external/carrier/dtos/errors/CarrierErrorResponse.js';
import { BaseCarrierDriver } from './BaseCarrierDriver.js';
import { CarrierRealClient } from './client/CarrierRealClient.js';

const DELIVERED = 'DELIVERED';

export class CarrierRealDriver extends BaseCarrierDriver<CarrierRealClient> {
  constructor(baseUrl: string) {
    super(new CarrierRealClient(baseUrl));
  }

  // The simulator numbers its own shipments, so there is nothing to stage.
  returnsShipmentCreated(_trackingNumber: string): Promise<Result<void, CarrierErrorResponse>> {
    return Promise.resolve(success(undefined));
  }

  returnsShipmentCreatedFor(_orderNumber: string, _trackingNumber: string): Promise<Result<void, CarrierErrorResponse>> {
    return Promise.resolve(success(undefined));
  }

  // The simulator can't be made unavailable, so there is nothing to stage.
  returnsUnavailable(): Promise<Result<void, CarrierErrorResponse>> {
    return Promise.resolve(success(undefined));
  }

  // A new shipment is IN_TRANSIT; only a delivery has to be reported to the simulator.
  returnsShipmentStatus(trackingNumber: string, status: string): Promise<Result<void, CarrierErrorResponse>> {
    if (status !== DELIVERED) return Promise.resolve(success(undefined));
    return this.client.markDelivered(trackingNumber);
  }

  close(): Promise<void> {
    return Promise.resolve();
  }
}
