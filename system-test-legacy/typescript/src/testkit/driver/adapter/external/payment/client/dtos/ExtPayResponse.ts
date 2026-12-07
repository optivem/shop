export interface ExtPayResponse {
  status: string;
  paymentReference?: string | null;
  amount?: number;
  reason?: string | null;
}
