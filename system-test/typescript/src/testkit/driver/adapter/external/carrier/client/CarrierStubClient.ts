import { type Result, success } from '../../../../../common/result.js';
import type { CarrierErrorResponse } from '../../../../port/external/carrier/dtos/errors/CarrierErrorResponse.js';
import { JsonWireMockClient } from '../../../shared/client/wiremock/json-wiremock-client.js';
import { BaseCarrierClient } from './BaseCarrierClient.js';
import type { ExtShipmentResponse } from './dtos/ExtShipmentResponse.js';

const SHIPMENTS_ENDPOINT = '/carrier/api/shipments';

export class CarrierStubClient extends BaseCarrierClient {
  private readonly wireMock: JsonWireMockClient;

  constructor(baseUrl: string) {
    super(baseUrl);
    this.wireMock = new JsonWireMockClient(baseUrl);
  }

  async configureCreateShipment(response: ExtShipmentResponse): Promise<Result<void, CarrierErrorResponse>> {
    await this.wireMock.stubPost(SHIPMENTS_ENDPOINT, response, 201);
    return success(undefined);
  }

  /** Answers only the create request for this order, so shipments created in parallel keep their own answers. */
  async configureCreateShipmentFor(orderNumber: string, response: ExtShipmentResponse): Promise<Result<void, CarrierErrorResponse>> {
    await this.wireMock.stubPostWithJsonField(SHIPMENTS_ENDPOINT, '$.orderNumber', orderNumber, response, 201);
    return success(undefined);
  }

  async configureCreateShipmentUnavailable(): Promise<Result<void, CarrierErrorResponse>> {
    await this.wireMock.stubPost(SHIPMENTS_ENDPOINT, { message: 'Carrier is temporarily unavailable' }, 503);
    return success(undefined);
  }

  async configureGetShipment(response: ExtShipmentResponse): Promise<Result<void, CarrierErrorResponse>> {
    await this.wireMock.stubGet(`${SHIPMENTS_ENDPOINT}/${response.trackingNumber}`, response);
    return success(undefined);
  }

  async close(): Promise<void> {
    await this.wireMock.removeStubs();
  }
}
