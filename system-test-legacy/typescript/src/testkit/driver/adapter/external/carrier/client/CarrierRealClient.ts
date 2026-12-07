import { type Result, success, failure } from '../../../../../common/result.js';
import type { CarrierErrorResponse } from '../../../../port/external/carrier/dtos/errors/CarrierErrorResponse.js';
import { BaseCarrierClient } from './BaseCarrierClient.js';

export class CarrierRealClient extends BaseCarrierClient {
  /** A simulator-only control: tells the simulator the shipment was delivered, as the real carrier would report it. */
  async markDelivered(trackingNumber: string): Promise<Result<void, CarrierErrorResponse>> {
    const response = await fetch(`${this.baseUrl}/api/shipments/${trackingNumber}/deliver`, { method: 'POST' });
    if (response.ok) return success(undefined);
    return failure({ message: `Shipment could not be marked delivered: ${trackingNumber}: ${response.status}` });
  }
}
