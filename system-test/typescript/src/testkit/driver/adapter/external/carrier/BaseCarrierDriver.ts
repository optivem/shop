import type { Result } from '../../../../common/result.js';
import type { CarrierErrorResponse } from '../../../port/external/carrier/dtos/errors/CarrierErrorResponse.js';
import type { CreateShipmentRequest } from '../../../port/external/carrier/dtos/CreateShipmentRequest.js';
import type { ShipmentResponse } from '../../../port/external/carrier/dtos/ShipmentResponse.js';
import type { CarrierDriver } from '../../../port/external/carrier/carrier-driver.js';
import type { BaseCarrierClient } from './client/BaseCarrierClient.js';

export abstract class BaseCarrierDriver<TClient extends BaseCarrierClient> implements CarrierDriver {
  protected constructor(protected readonly client: TClient) {}

  async goToCarrier(): Promise<Result<void, CarrierErrorResponse>> {
    return this.client.checkHealth();
  }

  async createShipment(request: CreateShipmentRequest): Promise<Result<ShipmentResponse, CarrierErrorResponse>> {
    return this.client.createShipment(request);
  }

  async getShipment(trackingNumber: string): Promise<Result<ShipmentResponse, CarrierErrorResponse>> {
    return this.client.getShipment(trackingNumber);
  }

  abstract returnsShipmentCreated(trackingNumber: string): Promise<Result<void, CarrierErrorResponse>>;
  abstract returnsShipmentCreatedFor(orderNumber: string, trackingNumber: string): Promise<Result<void, CarrierErrorResponse>>;
  abstract returnsUnavailable(): Promise<Result<void, CarrierErrorResponse>>;
  abstract returnsShipmentStatus(trackingNumber: string, status: string): Promise<Result<void, CarrierErrorResponse>>;
  abstract close(): Promise<void>;
}
