import { CouponService } from './coupon.service';

const NOW = new Date('2025-06-15T12:00:00Z');

const coupon = (
  overrides: Partial<{
    validFrom: Date | null;
    validTo: Date | null;
    usageLimit: number | null;
    usedCount: number;
  }> = {},
) => ({
  validFrom: null,
  validTo: null,
  usageLimit: null,
  usedCount: 0,
  ...overrides,
});

describe('CouponService.statusOf', () => {
  it('is Active for a coupon with no limits', () => {
    expect(CouponService.statusOf(coupon(), NOW)).toBe('Active');
  });

  it('is Not Yet Valid before the valid-from time', () => {
    expect(
      CouponService.statusOf(
        coupon({ validFrom: new Date('2099-01-01T00:00:00Z') }),
        NOW,
      ),
    ).toBe('Not Yet Valid');
  });

  it('is Expired after the valid-to time', () => {
    expect(
      CouponService.statusOf(
        coupon({ validTo: new Date('2000-12-31T23:59:59Z') }),
        NOW,
      ),
    ).toBe('Expired');
  });

  it('is Limit Reached once the used count has reached the usage limit', () => {
    expect(
      CouponService.statusOf(coupon({ usageLimit: 2, usedCount: 2 }), NOW),
    ).toBe('Limit Reached');
  });

  it('is Active below the usage limit', () => {
    expect(
      CouponService.statusOf(coupon({ usageLimit: 2, usedCount: 1 }), NOW),
    ).toBe('Active');
  });
});
