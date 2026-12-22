export const OrderStatus = {
  PLACED: 'PLACED',
  SHIPPED: 'SHIPPED',
  CANCELLED: 'CANCELLED',
  DELIVERED: 'DELIVERED',
} as const;

export type OrderStatus = (typeof OrderStatus)[keyof typeof OrderStatus];
