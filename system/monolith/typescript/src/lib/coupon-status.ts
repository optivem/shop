export type CouponStatus = 'Active' | 'Not Yet Valid' | 'Expired' | 'Limit Reached';

interface CouponLimits {
  validFrom?: Date | string | null;
  validTo?: Date | string | null;
  usageLimit?: number | null;
  usedCount: number;
}

/** Not Yet Valid before the valid-from time, Expired after the valid-to time, Limit Reached once used up, else Active. */
export function couponStatus(coupon: CouponLimits, now: Date): CouponStatus {
  if (coupon.validFrom && now < new Date(coupon.validFrom)) return 'Not Yet Valid';
  if (coupon.validTo && now > new Date(coupon.validTo)) return 'Expired';
  if (coupon.usageLimit !== undefined && coupon.usageLimit !== null && coupon.usedCount >= coupon.usageLimit) {
    return 'Limit Reached';
  }
  return 'Active';
}
