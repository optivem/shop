import type { Result } from '../../../../common/result.js';
import type { PaymentErrorResponse } from '../../../port/external/payment/dtos/errors/PaymentErrorResponse.js';
import type { PayRequest } from '../../../port/external/payment/dtos/PayRequest.js';
import type { PayResponse } from '../../../port/external/payment/dtos/PayResponse.js';
import type { PaymentDriver } from '../../../port/external/payment/payment-driver.js';
import type { BasePaymentClient } from './client/BasePaymentClient.js';

export abstract class BasePaymentDriver<TClient extends BasePaymentClient> implements PaymentDriver {
  protected constructor(protected readonly client: TClient) {}

  async goToPayment(): Promise<Result<void, PaymentErrorResponse>> {
    return this.client.checkHealth();
  }

  async pay(request: PayRequest): Promise<Result<PayResponse, PaymentErrorResponse>> {
    return this.client.pay(request);
  }

  abstract returnsApproved(paymentReference: string): Promise<Result<void, PaymentErrorResponse>>;
  abstract returnsDeclined(): Promise<Result<void, PaymentErrorResponse>>;
  abstract returnsUnavailable(): Promise<Result<void, PaymentErrorResponse>>;
  abstract close(): Promise<void>;
}
