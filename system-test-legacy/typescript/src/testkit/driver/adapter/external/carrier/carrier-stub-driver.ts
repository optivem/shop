import type { Result } from '../../../../common/result.js';
import type { CarrierErrorResponse } from '../../../port/external/carrier/dtos/errors/CarrierErrorResponse.js';
import { BaseCarrierDriver } from './BaseCarrierDriver.js';
import { CarrierStubClient } from './client/CarrierStubClient.js';

export class CarrierStubDriver extends BaseCarrierDriver<CarrierStubClient> {
  constructor(baseUrl: string) {
    super(new CarrierStubClient(baseUrl));
  }

  async returnsShipmentCreated(trackingNumber: string): Promise<Result<void, CarrierErrorResponse>> {
    return this.client.configureCreateShipment({ trackingNumber, status: 'IN_TRANSIT' });
  }

  async returnsShipmentStatus(trackingNumber: string, status: string): Promise<Result<void, CarrierErrorResponse>> {
    return this.client.configureGetShipment({ trackingNumber, status });
  }

  async close(): Promise<void> {
    await this.client.close();
  }
}
