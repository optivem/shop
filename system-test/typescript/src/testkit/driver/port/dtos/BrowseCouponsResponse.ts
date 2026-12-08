export interface BrowseCouponItem {
  code: string;
  discountRate: string;
  validFrom?: string;
  validTo?: string;
  usageLimit?: number;
  usedCount: number;
  /** Active, Not Yet Valid, Expired or Limit Reached. The API and the UI both give it, worked out against the Clock's time. */
  status?: string;
}

export interface BrowseCouponsResponse {
  coupons: BrowseCouponItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
