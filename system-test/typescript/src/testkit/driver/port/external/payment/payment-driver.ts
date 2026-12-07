import type { Result } from '../../../../common/result.js';
import type { PaymentErrorResponse } from './dtos/errors/PaymentErrorResponse.js';
import type { PayRequest } from './dtos/PayRequest.js';
import type { PayResponse } from './dtos/PayResponse.js';

export interface PaymentDriver {
  goToPayment(): Promise<Result<void, PaymentErrorResponse>>;
  pay(request: PayRequest): Promise<Result<PayResponse, PaymentErrorResponse>>;
  /** The next payments are approved with this reference. The real provider is not configurable, so it does nothing there. */
  returnsApproved(paymentReference: string): Promise<Result<void, PaymentErrorResponse>>;
  /** The next payments are declined. The real provider is not configurable, so it does nothing there. */
  returnsDeclined(): Promise<Result<void, PaymentErrorResponse>>;
  /** The next payments find the provider unavailable. The real provider is not configurable, so it does nothing there. */
  returnsUnavailable(): Promise<Result<void, PaymentErrorResponse>>;
  close(): Promise<void>;
}
