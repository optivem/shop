/**
 * The field error for an order line above the stock, or null when the stock covers it. A null or absent
 * stock means the ERP does not say, so nothing is rejected on it.
 */
export function stockError(availableQuantity: number | null | undefined, quantity: number): { field: string; message: string } | null {
  if (availableQuantity === null || availableQuantity === undefined) return null;
  const available = Math.max(0, availableQuantity);
  return quantity > available ? { field: 'quantity', message: `Only ${available} ${available === 1 ? 'unit is' : 'units are'} in stock` } : null;
}
