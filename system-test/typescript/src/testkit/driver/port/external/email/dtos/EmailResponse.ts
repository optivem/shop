export interface EmailResponse {
  id: string;
  to?: string;
  type?: string;
  orderNumber?: string;
  /** SENT once the email service has recorded the message. */
  status?: string;
}
