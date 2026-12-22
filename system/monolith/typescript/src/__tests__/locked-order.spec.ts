import { withLockedOrder } from '@/lib/db';

const statements: string[] = [];
const client = {
  query: jest.fn((sql: string) => {
    statements.push(sql);
    return Promise.resolve({ rows: [{ tracking_number: 'TRK-1' }] });
  }),
  release: jest.fn(),
};

jest.mock('pg', () => ({ Pool: jest.fn(() => ({ connect: () => Promise.resolve(client), on: jest.fn() })) }));

describe('withLockedOrder', () => {
  it('locks the row, moves the version on and commits after the work, in one transaction', async () => {
    let seen: string | null = null;

    await withLockedOrder('ORD-1', async (order) => {
      seen = order.trackingNumber;
      await order.bumpVersion();
      statements.push('work done');
    });

    expect(seen).toBe('TRK-1');
    expect(statements).toEqual([
      'BEGIN',
      'SELECT tracking_number FROM orders WHERE order_number = $1 FOR UPDATE',
      'UPDATE orders SET version = version + 1 WHERE order_number = $1',
      'work done',
      'COMMIT',
    ]);
  });
});
