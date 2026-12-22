import type { OrderStatus } from './order-status';

export type OrderAction = 'cancel' | 'ship' | 'deliver' | 'track';

/**
 * What the order details page offers: only a placed order can be changed, with shipping and delivering kept to
 * admins (UC-012 BR-3), and only a shipped one can be tracked (UC-015 BR-1).
 */
export function orderActions(status: OrderStatus, isAdmin: boolean): OrderAction[] {
  if (status === 'PLACED') {
    return isAdmin ? ['cancel', 'ship', 'deliver'] : ['cancel'];
  }
  return status === 'SHIPPED' ? ['track'] : [];
}
