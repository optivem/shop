import type Decimal from 'decimal.js';

export class BrowseCouponsItemResponse {
  code!: string;
  discountRate!: Decimal;
  validFrom!: string | null;
  validTo!: string | null;
  usageLimit!: number | null;
  usedCount!: number;
  /** Active, Not Yet Valid, Expired or Limit Reached, worked out against the Clock's time. */
  status!: string;
}

export class BrowseCouponsResponse {
  coupons!: BrowseCouponsItemResponse[];
  page!: number;
  size!: number;
  totalElements!: number;
  totalPages!: number;
}
