// Shipping and tracking on the order details page; a shipped order can no longer be changed there.
import { afterEach, expect, it, vi } from 'vitest';
import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { OrderDetails } from '../../pages/OrderDetails';
import { isViewOrderDetailsResponse } from '../../types/api.guards';
import { orderService } from '../../services/order-service';
import type { ViewOrderDetailsResponse } from '../../types/api.types';
import { createMockAuth, renderWithProviders } from '../test-utils';

const shipped: ViewOrderDetailsResponse = {
  orderNumber: 'ORD-1',
  orderTimestamp: '2026-11-01T09:00:00Z',
  country: 'DE',
  sku: 'HP-15',
  quantity: 1,
  unitPrice: '699.99',
  basePrice: '699.99',
  discountRate: '0.0000',
  discountAmount: '0.00',
  subtotalPrice: '699.99',
  taxRate: '0.1900',
  taxAmount: '133.00',
  totalPrice: '832.99',
  appliedCouponCode: null,
  status: 'SHIPPED',
  trackingNumber: 'TRK-000001',
};

afterEach(() => vi.restoreAllMocks());

it('accepts a shipped order from the API', () => {
  expect(isViewOrderDetailsResponse(shipped)).toBe(true);
});

it('shows the SHIPPED status and offers no Cancel or Deliver', async () => {
  vi.spyOn(orderService, 'getOrder').mockResolvedValue({ success: true, data: shipped });
  renderWithProviders(<OrderDetails />, {
    routePath: '/order-details/:orderNumber',
    initialEntry: '/order-details/ORD-1',
    auth: createMockAuth({}, ['ADMIN']),
  });

  expect(await screen.findByLabelText('Display Status')).toHaveTextContent('SHIPPED');
  expect(screen.queryByRole('button', { name: 'Cancel Order' })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Deliver Order' })).not.toBeInTheDocument();
});

const placed: ViewOrderDetailsResponse = { ...shipped, status: 'PLACED', trackingNumber: null };

function renderOrder(roles: string[]) {
  renderWithProviders(<OrderDetails />, {
    routePath: '/order-details/:orderNumber',
    initialEntry: '/order-details/ORD-1',
    auth: createMockAuth({}, roles),
  });
}

it('lets an admin ship a placed order, then shows its tracking number', async () => {
  vi.spyOn(orderService, 'getOrder')
    .mockResolvedValueOnce({ success: true, data: placed })
    .mockResolvedValue({ success: true, data: shipped });
  const shipOrder = vi.spyOn(orderService, 'shipOrder').mockResolvedValue({ success: true, data: undefined });
  renderOrder(['ADMIN']);

  await userEvent.click(await screen.findByRole('button', { name: 'Ship Order' }));

  expect(shipOrder).toHaveBeenCalledWith('ORD-1');
  expect(await screen.findByLabelText('Display Tracking Number')).toHaveTextContent('TRK-000001');
  expect(screen.getByRole('alert')).toHaveTextContent('Order has been shipped successfully');
  expect(screen.queryByRole('button', { name: 'Ship Order' })).not.toBeInTheDocument();
});

it('offers a customer no Ship Order on a placed order, and nothing to track', async () => {
  vi.spyOn(orderService, 'getOrder').mockResolvedValue({ success: true, data: placed });
  renderOrder(['CUSTOMER']);

  expect(await screen.findByRole('button', { name: 'Cancel Order' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Ship Order' })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Track Order' })).not.toBeInTheDocument();
  expect(screen.queryByLabelText('Display Tracking Number')).not.toBeInTheDocument();
});

it.each([['ADMIN'], ['CUSTOMER']])('shows a %s the tracking number and the shipment status', async (role) => {
  vi.spyOn(orderService, 'getOrder').mockResolvedValue({ success: true, data: shipped });
  vi.spyOn(orderService, 'trackOrder').mockResolvedValue({
    success: true,
    data: { trackingNumber: 'TRK-000001', status: 'IN_TRANSIT' },
  });
  renderOrder([role]);

  await userEvent.click(await screen.findByRole('button', { name: 'Track Order' }));

  expect(await screen.findByLabelText('Display Shipment Status')).toHaveTextContent('IN_TRANSIT');
  expect(screen.getByLabelText('Display Tracking Number')).toHaveTextContent('TRK-000001');
});

it('shows the order as delivered once the carrier reports the delivery', async () => {
  vi.spyOn(orderService, 'getOrder')
    .mockResolvedValueOnce({ success: true, data: shipped })
    .mockResolvedValue({ success: true, data: { ...shipped, status: 'DELIVERED' } });
  vi.spyOn(orderService, 'trackOrder').mockResolvedValue({
    success: true,
    data: { trackingNumber: 'TRK-000001', status: 'DELIVERED' },
  });
  renderOrder(['CUSTOMER']);

  await userEvent.click(await screen.findByRole('button', { name: 'Track Order' }));

  await waitFor(() => expect(screen.getByLabelText('Display Status')).toHaveTextContent('DELIVERED'));
  expect(screen.getByLabelText('Display Shipment Status')).toHaveTextContent('DELIVERED');
  expect(screen.queryByRole('button', { name: 'Track Order' })).not.toBeInTheDocument();
});
