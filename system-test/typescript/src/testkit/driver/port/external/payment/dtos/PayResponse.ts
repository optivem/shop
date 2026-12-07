export interface PayResponse {
  /** APPROVED or DECLINED. */
  status: string;
  paymentReference?: string;
  amount: number;
}
