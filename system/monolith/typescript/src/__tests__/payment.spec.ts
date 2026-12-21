import Decimal from 'decimal.js';
import { resetExternalCallPolicies } from '../lib/resilience';
import { takePayment } from '../lib/payment';

function mockPayment(body: unknown, status = 200) {
  return jest.spyOn(global, 'fetch').mockResolvedValue(new Response(JSON.stringify(body), { status }));
}

function sentBody(fetchSpy: ReturnType<typeof mockPayment>): unknown {
  const init = fetchSpy.mock.calls[0]?.[1];
  return JSON.parse(init?.body as string);
}

afterEach(() => {
  jest.restoreAllMocks();
  resetExternalCallPolicies();
});

describe('takePayment', () => {
  it('takes the total with the default token and returns the payment reference', async () => {
    const fetchSpy = mockPayment({ status: 'APPROVED', paymentReference: 'PAY-1' });
    await expect(takePayment(new Decimal('22.00'))).resolves.toBe('PAY-1');
    expect(sentBody(fetchSpy)).toEqual({ amount: 22, paymentToken: 'tok_approved' });
  });

  it('passes the request token to the provider unchanged', async () => {
    const fetchSpy = mockPayment({ status: 'APPROVED', paymentReference: 'PAY-2' });
    await takePayment(new Decimal('11.00'), 'tok_custom');
    expect(sentBody(fetchSpy)).toEqual({ amount: 11, paymentToken: 'tok_custom' });
  });

  it('takes no payment for a free order', async () => {
    const fetchSpy = mockPayment({ status: 'APPROVED', paymentReference: 'PAY-3' });
    await expect(takePayment(new Decimal(0))).resolves.toBeNull();
    expect(fetchSpy).not.toHaveBeenCalled();
  });
});
