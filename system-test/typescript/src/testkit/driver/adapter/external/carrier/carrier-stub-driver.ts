import type { Result } from '../../../../common/result.js';
import type { CarrierErrorResponse } from '../../../port/external/carrier/dtos/errors/CarrierErrorResponse.js';
import { BaseCarrierDriver } from './BaseCarrierDriver.js';
import { CarrierStubClient } from './client/CarrierStubClient.js';

const IN_TRANSIT = 'IN_TRANSIT';

export class CarrierStubDriver extends BaseCarrierDriver<CarrierStubClient> {
  /** The order of each shipment staged for one, by tracking number, so a later status still names its order. */
  private readonly orderNumbers = new Map<string, string>();

  constructor(baseUrl: string) {
    super(new CarrierStubClient(baseUrl));
  }

  async returnsShipmentCreated(trackingNumber: string): Promise<Result<void, CarrierErrorResponse>> {
    return this.client.configureCreateShipment({ trackingNumber, status: IN_TRANSIT });
  }

  async returnsShipmentCreatedFor(orderNumber: string, trackingNumber: string): Promise<Result<void, CarrierErrorResponse>> {
    this.orderNumbers.set(trackingNumber, orderNumber);
    const created = await this.client.configureCreateShipmentFor(orderNumber, { trackingNumber, orderNumber, status: IN_TRANSIT });
    return created.success ? this.returnsShipmentStatus(trackingNumber, IN_TRANSIT) : created;
  }

  async returnsUnavailable(): Promise<Result<void, CarrierErrorResponse>> {
    return this.client.configureCreateShipmentUnavailable();
  }

  async returnsShipmentStatus(trackingNumber: string, status: string): Promise<Result<void, CarrierErrorResponse>> {
    return this.client.configureGetShipment({ trackingNumber, orderNumber: this.orderNumbers.get(trackingNumber), status });
  }

  async close(): Promise<void> {
    await this.client.close();
  }
}
