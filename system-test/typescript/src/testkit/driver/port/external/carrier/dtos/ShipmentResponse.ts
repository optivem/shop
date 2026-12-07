export interface ShipmentResponse {
  trackingNumber: string;
  orderNumber?: string;
  /** IN_TRANSIT or DELIVERED. */
  status: string;
}
