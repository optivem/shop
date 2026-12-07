import { type Result, success } from '../../../../../common/result.js';
import type { PaymentErrorResponse } from '../../../../port/external/payment/dtos/errors/PaymentErrorResponse.js';
import { JsonWireMockClient } from '../../../shared/client/wiremock/json-wiremock-client.js';
import { BasePaymentClient } from './BasePaymentClient.js';
import type { ExtPayResponse } from './dtos/ExtPayResponse.js';
import type { ExtPaymentErrorResponse } from './dtos/errors/ExtPaymentErrorResponse.js';

const PAYMENTS_ENDPOINT = '/payment/api/payments';

export class PaymentStubClient extends BasePaymentClient {
  private readonly wireMock: JsonWireMockClient;

  constructor(baseUrl: string) {
    super(baseUrl);
    this.wireMock = new JsonWireMockClient(baseUrl);
  }

  async configurePay(response: ExtPayResponse): Promise<Result<void, PaymentErrorResponse>> {
    await this.wireMock.stubPost(PAYMENTS_ENDPOINT, response);
    return success(undefined);
  }

  async configureUnavailable(): Promise<Result<void, PaymentErrorResponse>> {
    const body: ExtPaymentErrorResponse = { message: 'Payment provider is temporarily unavailable' };
    await this.wireMock.stubPost(PAYMENTS_ENDPOINT, body, 503);
    return success(undefined);
  }

  async close(): Promise<void> {
    await this.wireMock.removeStubs();
  }
}
