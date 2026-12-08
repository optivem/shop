import { couponStatus } from '@/lib/coupon-status';

const NOW = new Date('2025-06-15T12:00:00Z');

describe('couponStatus', () => {
  it('is Active for a coupon with no limits', () => {
    expect(couponStatus({ usedCount: 0 }, NOW)).toBe('Active');
  });

  it('is Not Yet Valid before the valid-from time', () => {
    expect(couponStatus({ validFrom: new Date('2099-01-01T00:00:00Z'), usedCount: 0 }, NOW)).toBe('Not Yet Valid');
  });

  it('is Expired after the valid-to time', () => {
    expect(couponStatus({ validTo: '2000-12-31T23:59:59Z', usedCount: 0 }, NOW)).toBe('Expired');
  });

  it('is Limit Reached once the used count has reached the usage limit', () => {
    expect(couponStatus({ usageLimit: 2, usedCount: 2 }, NOW)).toBe('Limit Reached');
  });

  it('is Active below the usage limit', () => {
    expect(couponStatus({ usageLimit: 2, usedCount: 1 }, NOW)).toBe('Active');
  });

  it('reports Expired before Limit Reached', () => {
    expect(couponStatus({ validTo: '2000-12-31T23:59:59Z', usageLimit: 1, usedCount: 1 }, NOW)).toBe('Expired');
  });
});
