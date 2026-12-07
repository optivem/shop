import type { Result } from '../../../../common/result.js';
import { success } from '../../../../common/result.js';
import type { PaymentErrorResponse } from '../../../port/external/payment/dtos/errors/PaymentErrorResponse.js';
import { BasePaymentDriver } from './BasePaymentDriver.js';
import { PaymentRealClient } from './client/PaymentRealClient.js';

export class PaymentRealDriver extends BasePaymentDriver<PaymentRealClient> {
  constructor(baseUrl: string) {
    super(new PaymentRealClient(baseUrl));
  }

  // The simulator is not configured by the tests: it picks the outcome from the payment token.
  returnsApproved(_paymentReference: string): Promise<Result<void, PaymentErrorResponse>> {
    return Promise.resolve(success(undefined));
  }

  returnsDeclined(): Promise<Result<void, PaymentErrorResponse>> {
    return Promise.resolve(success(undefined));
  }

  returnsUnavailable(): Promise<Result<void, PaymentErrorResponse>> {
    return Promise.resolve(success(undefined));
  }

  close(): Promise<void> {
    return Promise.resolve();
  }
}
