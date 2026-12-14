import { expect } from '@playwright/test';
import { withEmail } from '../../../../src/testkit/fixtures/withEmail.js';
import type { ExternalSystemMode } from '../../../../src/testkit/dsl/port/external-system-mode.js';

// What the Email service promises: it accepts a message and records it so it can be looked up, or it is unavailable.
// The simulator picks the outcome from the recipient; the stub is told which outcome to give.
const RECORDED_ID = 'EML-000123';
const UNAVAILABLE_RECIPIENT = 'unavailable@example.com';

function email(to: string) {
  return { to, type: 'ORDER_PLACED', orderNumber: 'ORD-1001' };
}

export function registerEmailContractTests(externalSystemMode: ExternalSystemMode): void {
  const test = withEmail(externalSystemMode);

  test('shouldBeAbleToGoToEmail', async ({ email: driver }) => {
    const result = await driver.goToEmail();

    expect(result.success).toBe(true);
  });

  test('shouldAcceptAndRecordAnEmail', async ({ email: driver }) => {
    const request = email('customer@example.com');
    await driver.returnsAccepted(RECORDED_ID, request);

    const sent = await driver.send(request);

    expect(sent).toMatchObject({ success: true, value: { status: 'SENT' } });
    expect(sent.success && sent.value.id).toBeTruthy();

    const found = await driver.findSent(sent.success ? sent.value.id : '');

    expect(found).toMatchObject({
      success: true,
      value: { to: 'customer@example.com', type: 'ORDER_PLACED', orderNumber: 'ORD-1001' },
    });
  });

  test('shouldFailWhenEmailServiceIsUnavailable', async ({ email: driver }) => {
    await driver.returnsUnavailable();

    const result = await driver.send(email(UNAVAILABLE_RECIPIENT));

    expect(result.success).toBe(false);
  });
}
