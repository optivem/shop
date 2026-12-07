export interface PayRequest {
  amount: number;
  /** What the customer pays with. The simulator picks its outcome from it: tok_declined and tok_unavailable, anything else is approved. */
  paymentToken: string;
}
