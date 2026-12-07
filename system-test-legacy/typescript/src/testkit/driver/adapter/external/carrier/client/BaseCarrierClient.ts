import { type Result, success, failure } from '../../../../../common/result.js';
import type { CarrierErrorResponse } from '../../../../port/external/carrier/dtos/errors/CarrierErrorResponse.js';
import type { CreateShipmentRequest } from '../../../../port/external/carrier/dtos/CreateShipmentRequest.js';
import type { ShipmentResponse } from '../../../../port/external/carrier/dtos/ShipmentResponse.js';
import type { ExtShipmentResponse } from './dtos/ExtShipmentResponse.js';
import type { ExtCarrierErrorResponse } from './dtos/errors/ExtCarrierErrorResponse.js';

export abstract class BaseCarrierClient {
  constructor(protected readonly baseUrl: string) {}

  async checkHealth(): Promise<Result<void, CarrierErrorResponse>> {
    const response = await fetch(`${this.baseUrl}/health`);
    if (response.ok) return success(undefined);
    return failure({ message: `Carrier service not available: ${response.status}` });
  }

  async createShipment(request: CreateShipmentRequest): Promise<Result<ShipmentResponse, CarrierErrorResponse>> {
    const response = await fetch(`${this.baseUrl}/api/shipments`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ orderNumber: request.orderNumber }),
    });
    return this.toShipment(response, 'Shipment could not be created');
  }

  async getShipment(trackingNumber: string): Promise<Result<ShipmentResponse, CarrierErrorResponse>> {
    const response = await fetch(`${this.baseUrl}/api/shipments/${trackingNumber}`);
    return this.toShipment(response, `Shipment not found: ${trackingNumber}`);
  }

  private async toShipment(response: Response, failureMessage: string): Promise<Result<ShipmentResponse, CarrierErrorResponse>> {
    if (response.ok) {
      const data = (await response.json()) as ExtShipmentResponse;
      return success({ trackingNumber: data.trackingNumber, orderNumber: data.orderNumber, status: data.status });
    }
    const error = (await response.json().catch(() => ({}))) as ExtCarrierErrorResponse;
    return failure({ message: error.message ?? `${failureMessage}: ${response.status}` });
  }
}
