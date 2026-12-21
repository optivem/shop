import { stockError } from '@/lib/stock';

describe('stockError', () => {
  it('rejects a quantity above the stock with the units in stock', () => {
    expect(stockError(2, 3)).toEqual({ field: 'quantity', message: 'Only 2 units are in stock' });
  });

  it('uses the singular when one unit is in stock', () => {
    expect(stockError(1, 2)).toEqual({ field: 'quantity', message: 'Only 1 unit is in stock' });
  });

  it('accepts a quantity up to the stock', () => {
    expect(stockError(2, 2)).toBeNull();
  });

  it('rejects any quantity when nothing is in stock', () => {
    expect(stockError(0, 1)).toEqual({ field: 'quantity', message: 'Only 0 units are in stock' });
  });

  it('does not reject when the ERP does not say', () => {
    expect(stockError(null, 5)).toBeNull();
    expect(stockError(undefined, 5)).toBeNull();
  });
});
