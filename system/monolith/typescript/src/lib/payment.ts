import type Decimal from 'decimal.js';
import { PAYMENT_APPROVED, pay } from './external';

/** The token paid with when the request names none; the payment provider approves it. */
export const DEFAULT_PAYMENT_TOKEN = 'tok_approved';

export const PAYMENT_DECLINED = 'Payment was declined';

/** The payment provider answered and declined the payment; no order is placed. */
export class PaymentDeclinedError extends Error {
  constructor(readonly reason: string | null) {
    super(PAYMENT_DECLINED);
    this.name = 'PaymentDeclinedError';
  }
}

/**
 * Takes the order's total and returns the provider's payment reference. Called last, once every
 * check that can refuse the order has passed, and before the order is stored: a payment is never
 * taken for an order that is not placed (UC-001 BR-13).
 */
export async function takePayment(totalPrice: Decimal, paymentToken?: string | null): Promise<string | null> {
  // Nothing to pay for a free order (a full discount), so the provider is not asked to take 0.00.
  if (totalPrice.lte(0)) {
    return null;
  }
  const token = paymentToken?.trim() ? paymentToken : DEFAULT_PAYMENT_TOKEN;
  const payment = await pay(totalPrice, token);
  if (payment.status !== PAYMENT_APPROVED) {
    throw new PaymentDeclinedError(payment.reason ?? null);
  }
  return payment.paymentReference ?? null;
}
