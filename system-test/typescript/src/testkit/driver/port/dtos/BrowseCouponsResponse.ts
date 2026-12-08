export interface BrowseCouponItem {
  code: string;
  discountRate: string;
  validFrom?: string;
  validTo?: string;
  usageLimit?: number;
  usedCount: number;
  /** Active, Not Yet Valid, Expired or Limit Reached. Only the UI shows it; the API response has none. */
  status?: string;
}

export interface BrowseCouponsResponse {
  coupons: BrowseCouponItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
