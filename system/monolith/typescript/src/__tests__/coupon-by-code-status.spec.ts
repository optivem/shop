import type { NextRequest } from 'next/server';
import { GET } from '@/app/api/coupons/[code]/route';
import { findCouponByCode } from '@/lib/db';
import { getCurrentTime } from '@/lib/external';

jest.mock('@/lib/db', () => ({ findCouponByCode: jest.fn() }));
jest.mock('@/lib/external', () => ({ getCurrentTime: jest.fn() }));

const NOW = new Date('2025-06-15T12:00:00Z');

function coupon(overrides: Record<string, unknown> = {}) {
  return {
    code: 'SAVE10',
    discount_rate: '0.10',
    valid_from: null,
    valid_to: null,
    usage_limit: null,
    used_count: 0,
    ...overrides,
  };
}

async function viewStatus(row: ReturnType<typeof coupon>): Promise<string> {
  (findCouponByCode as jest.Mock).mockResolvedValue(row);
  const response = await GET({} as NextRequest, { params: Promise.resolve({ code: row.code }) });
  return ((await response.json()) as { status: string }).status;
}

describe('GET /api/coupons/{code} status', () => {
  beforeEach(() => {
    (getCurrentTime as jest.Mock).mockResolvedValue(NOW);
  });

  it('is Active for a coupon with no limits', async () => {
    expect(await viewStatus(coupon())).toBe('Active');
  });

  it('is Not Yet Valid before the valid-from time of the Clock', async () => {
    expect(await viewStatus(coupon({ valid_from: new Date('2099-01-01T00:00:00Z') }))).toBe('Not Yet Valid');
  });

  it('is Expired after the valid-to time of the Clock', async () => {
    expect(await viewStatus(coupon({ valid_to: new Date('2000-12-31T23:59:59Z') }))).toBe('Expired');
  });

  it('is Limit Reached once the usage limit is used up', async () => {
    expect(await viewStatus(coupon({ usage_limit: 2, used_count: 2 }))).toBe('Limit Reached');
  });

  it('falls back to the server time when the Clock is unreachable', async () => {
    (getCurrentTime as jest.Mock).mockRejectedValue(new Error('down'));
    expect(await viewStatus(coupon({ valid_to: new Date('2000-12-31T23:59:59Z') }))).toBe('Expired');
  });
});
