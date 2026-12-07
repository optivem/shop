import type { Result } from '../../../../common/result.js';
import type { PaymentErrorResponse } from '../../../port/external/payment/dtos/errors/PaymentErrorResponse.js';
import { BasePaymentDriver } from './BasePaymentDriver.js';
import { PaymentStubClient } from './client/PaymentStubClient.js';

export class PaymentStubDriver extends BasePaymentDriver<PaymentStubClient> {
  constructor(baseUrl: string) {
    super(new PaymentStubClient(baseUrl));
  }

  async returnsApproved(paymentReference: string): Promise<Result<void, PaymentErrorResponse>> {
    return this.client.configurePay({ status: 'APPROVED', paymentReference });
  }

  async returnsDeclined(): Promise<Result<void, PaymentErrorResponse>> {
    return this.client.configurePay({ status: 'DECLINED', paymentReference: null, reason: 'Card declined' });
  }

  async returnsUnavailable(): Promise<Result<void, PaymentErrorResponse>> {
    return this.client.configureUnavailable();
  }

  async close(): Promise<void> {
    await this.client.close();
  }
}
