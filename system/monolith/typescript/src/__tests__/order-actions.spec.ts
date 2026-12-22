import { orderActions } from '@/lib/order-actions';

describe('the order details page actions', () => {
  it('lets an admin cancel, ship or deliver a placed order', () => {
    expect(orderActions('PLACED', true)).toEqual(['cancel', 'ship', 'deliver']);
  });

  it('offers a customer only Cancel on a placed order', () => {
    expect(orderActions('PLACED', false)).toEqual(['cancel']);
  });

  it.each([true, false])('lets whoever sees a shipped order track it (admin: %s)', (isAdmin) => {
    expect(orderActions('SHIPPED', isAdmin)).toEqual(['track']);
  });

  it.each(['CANCELLED', 'DELIVERED'] as const)('offers nothing on a %s order', (status) => {
    expect(orderActions(status, true)).toEqual([]);
  });
});
