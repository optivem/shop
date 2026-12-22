import { decide, safeReturnTo } from '@/lib/auth/policy';

const customer = { roles: ['CUSTOMER'] };
const admin = { roles: ['ADMIN'] };

describe('decide', () => {
  it.each([
    ['GET', '/health'],
    ['GET', '/livez'],
    ['GET', '/readyz'],
    ['GET', '/login'],
    ['GET', '/login/callback'],
    ['POST', '/logout'],
    ['GET', '/api/products'],
    ['GET', '/api/products/BOOK-123'],
    ['GET', '/api/products/BOOK-123/image'],
    ['GET', '/'],
    ['GET', '/products/HP-15'],
    ['GET', '/cart'],
    ['GET', '/sign-in'],
    ['GET', '/sign-up'],
  ])('%s %s is public', (method, path) => {
    expect(decide(method, path, null)).toBe('allow');
  });

  it.each([
    ['GET', '/order-history'],
    ['GET', '/account'],
    ['GET', '/order-details/ORD-1'],
    ['GET', '/api/orders'],
    ['GET', '/api/orders/ORD-1'],
    ['GET', '/api/orders/ORD-1/tracking'],
    ['POST', '/api/orders/ORD-1/cancel'],
    ['GET', '/api/unknown-route'],
    ['POST', '/api/products'],
    ['DELETE', '/api/products/BOOK-123'],
    ['GET', '/api/account/profile'],
    ['PUT', '/api/account/profile'],
  ])('%s %s needs authentication but no particular role', (method, path) => {
    expect(decide(method, path, null)).toBe('unauthenticated');
    expect(decide(method, path, customer)).toBe('allow');
    expect(decide(method, path, admin)).toBe('allow');
  });

  it.each([
    ['POST', '/api/orders'],
    ['GET', '/new-order'],
    ['GET', '/checkout'],
    ['GET', '/checkout/confirmation'],
  ])('%s %s is CUSTOMER only', (method, path) => {
    expect(decide(method, path, null)).toBe('unauthenticated');
    expect(decide(method, path, customer)).toBe('allow');
    expect(decide(method, path, admin)).toBe('forbidden');
  });

  it.each([
    ['POST', '/api/orders/ORD-1/ship'],
    ['POST', '/api/orders/ORD-1/deliver'],
    ['GET', '/api/coupons'],
    ['POST', '/api/coupons'],
    ['GET', '/api/admin/recall/ABC'],
    ['GET', '/api/admin/customers'],
    ['GET', '/admin-coupons'],
  ])('%s %s is ADMIN only', (method, path) => {
    expect(decide(method, path, null)).toBe('unauthenticated');
    expect(decide(method, path, customer)).toBe('forbidden');
    expect(decide(method, path, admin)).toBe('allow');
  });
});

describe('safeReturnTo', () => {
  it('keeps same-site paths', () => {
    expect(safeReturnTo('/order-history?x=1')).toBe('/order-history?x=1');
  });

  it.each([
    null,
    undefined,
    '',
    'https://evil.example',
    '//evil.example',
    String.raw`/\evil.example`,
    '/\t/evil.example',
    '/\r/evil.example',
    '/\n/evil.example',
  ])(
    'falls back to / for %s',
    (value) => {
      expect(safeReturnTo(value)).toBe('/');
    }
  );
});
