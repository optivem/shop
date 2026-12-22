export const ADMIN = 'ADMIN';
export const CUSTOMER = 'CUSTOMER';

export type Decision = 'allow' | 'unauthenticated' | 'forbidden';

export interface Principal {
  roles: readonly string[];
}

const PUBLIC_PATHS = new Set(['/health', '/livez', '/readyz', '/login', '/login/callback', '/logout', '/sign-in', '/sign-up']);

// The product catalog is public: anonymous visitors may browse and view products (read-only), and the
// storefront pages around it (catalog, product pages, cart) never ask to sign in (storefront-ux §2).
const PUBLIC_RULES: readonly ((method: string, path: string) => boolean)[] = [
  (method, path) => method === 'GET' && path === '/api/products',
  (method, path) => method === 'GET' && /^\/api\/products\/[^/]+$/.test(path),
  (method, path) => method === 'GET' && /^\/api\/products\/[^/]+\/image$/.test(path),
  (method, path) => method === 'GET' && (path === '/' || path === '/cart'),
  (method, path) => method === 'GET' && /^\/products\/[^/]+$/.test(path),
];

const ADMIN_ONLY: readonly ((method: string, path: string) => boolean)[] = [
  (method, path) => method === 'POST' && /^\/api\/orders\/[^/]+\/ship$/.test(path),
  (method, path) => method === 'POST' && /^\/api\/orders\/[^/]+\/deliver$/.test(path),
  (_method, path) => path === '/api/coupons',
  (_method, path) => path === '/api/admin' || path.startsWith('/api/admin/'),
  (_method, path) => path === '/admin-coupons',
];

// Placing an order is the customer's job: admins (who hold no CUSTOMER role) manage orders but do not place them.
const CUSTOMER_ONLY: readonly ((method: string, path: string) => boolean)[] = [
  (method, path) => method === 'POST' && path === '/api/orders',
  (_method, path) => path === '/new-order',
  (_method, path) => path === '/checkout' || path === '/checkout/confirmation',
];

/**
 * The single place that says who may call what. Secure by default: anything not listed as public needs an
 * authenticated principal, so a new route is protected until a rule opens it up.
 */
export function decide(method: string, path: string, principal: Principal | null): Decision {
  if (PUBLIC_PATHS.has(path) || PUBLIC_RULES.some((rule) => rule(method, path))) {
    return 'allow';
  }
  if (!principal) {
    return 'unauthenticated';
  }
  if (ADMIN_ONLY.some((rule) => rule(method, path)) && !principal.roles.includes(ADMIN)) {
    return 'forbidden';
  }
  if (CUSTOMER_ONLY.some((rule) => rule(method, path)) && !principal.roles.includes(CUSTOMER)) {
    return 'forbidden';
  }
  return 'allow';
}

export function isApiPath(path: string): boolean {
  return path === '/api' || path.startsWith('/api/');
}

/** Only same-site relative paths are accepted as post-login destinations (no open redirect). */
export function safeReturnTo(value: string | null | undefined): string {
  // Control characters are rejected too: browsers strip tab, CR and LF from a URL, so '/\t/evil.com' would be
  // followed as '//evil.com'.
  const sameSite =
    !!value && value.startsWith('/') && !value.startsWith('//') && !value.startsWith('/\\') && !hasControlCharacter(value);
  return sameSite ? value : '/';
}

function hasControlCharacter(value: string): boolean {
  return [...value].some((c) => c < '\u0020' || c === '\u007f');
}
