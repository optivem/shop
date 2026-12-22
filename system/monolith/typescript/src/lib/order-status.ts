export const ORDER_STATUSES = ['PLACED', 'SHIPPED', 'CANCELLED', 'DELIVERED'] as const;

export type OrderStatus = (typeof ORDER_STATUSES)[number];

/** Where a shipment is, as the carrier reports it. */
export const CARRIER_SHIPMENT_STATUSES = ['IN_TRANSIT', 'DELIVERED'] as const;
