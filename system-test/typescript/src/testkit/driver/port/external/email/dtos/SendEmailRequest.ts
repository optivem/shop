export interface SendEmailRequest {
  to: string;
  /** ORDER_PLACED, ORDER_CANCELLED or ORDER_DELIVERED. */
  type: string;
  orderNumber?: string;
}
