// A shipped order reaches the order details page and can no longer be changed there.
import { afterEach, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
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
