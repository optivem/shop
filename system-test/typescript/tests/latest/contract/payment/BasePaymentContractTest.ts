import { expect } from '@playwright/test';
import { withPayment } from '../../../../src/testkit/fixtures/withPayment.js';
import type { ExternalSystemMode } from '../../../../src/testkit/dsl/port/external-system-mode.js';

// What the Payment provider promises: it approves a payment with a reference, declines one, or is unavailable.
// The simulator picks the outcome from the payment token; the stub is told which outcome to give.
const APPROVED_REFERENCE = 'PAY-000123';

export function registerPaymentContractTests(externalSystemMode: ExternalSystemMode): void {
  const test = withPayment(externalSystemMode);

  test('shouldBeAbleToGoToPayment', async ({ payment }) => {
    const result = await payment.goToPayment();

    expect(result.success).toBe(true);
  });

  test('shouldApprovePaymentWithReference', async ({ payment }) => {
    await payment.returnsApproved(APPROVED_REFERENCE);

    const result = await payment.pay({ amount: 25, paymentToken: 'tok_approved' });

    expect(result).toMatchObject({ success: true, value: { status: 'APPROVED' } });
    expect(result.success && result.value.paymentReference).toBeTruthy();
  });

  test('shouldDeclinePaymentWithoutReference', async ({ payment }) => {
    await payment.returnsDeclined();

    const result = await payment.pay({ amount: 25, paymentToken: 'tok_declined' });

    expect(result).toMatchObject({ success: true, value: { status: 'DECLINED' } });
    expect(result.success && result.value.paymentReference).toBeUndefined();
  });

  test('shouldFailWhenPaymentProviderIsUnavailable', async ({ payment }) => {
    await payment.returnsUnavailable();

    const result = await payment.pay({ amount: 25, paymentToken: 'tok_unavailable' });

    expect(result.success).toBe(false);
  });
}
