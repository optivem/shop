import { type Result, success, failure } from '../../../../../common/result.js';
import type { PaymentErrorResponse } from '../../../../port/external/payment/dtos/errors/PaymentErrorResponse.js';
import type { PayRequest } from '../../../../port/external/payment/dtos/PayRequest.js';
import type { PayResponse } from '../../../../port/external/payment/dtos/PayResponse.js';
import type { ExtPayResponse } from './dtos/ExtPayResponse.js';
import type { ExtPaymentErrorResponse } from './dtos/errors/ExtPaymentErrorResponse.js';

export abstract class BasePaymentClient {
  constructor(protected readonly baseUrl: string) {}

  async checkHealth(): Promise<Result<void, PaymentErrorResponse>> {
    const response = await fetch(`${this.baseUrl}/health`);
    if (response.ok) return success(undefined);
    return failure({ message: `Payment service not available: ${response.status}` });
  }

  async pay(request: PayRequest): Promise<Result<PayResponse, PaymentErrorResponse>> {
    const response = await fetch(`${this.baseUrl}/api/payments`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ amount: request.amount, paymentToken: request.paymentToken }),
    });
    if (response.ok) {
      const data = (await response.json()) as ExtPayResponse;
      return success({
        status: data.status,
        paymentReference: data.paymentReference ?? undefined,
        amount: data.amount ?? request.amount,
      });
    }
    const error = (await response.json().catch(() => ({}))) as ExtPaymentErrorResponse;
    return failure({ message: error.message ?? `Payment failed: ${response.status}` });
  }
}
