// The single place that decides who may call what. The AuthGuard consults this table for every
// request, so a new controller route is protected without anyone remembering to annotate it.

export type Access = 'public' | 'authenticated' | 'admin' | 'customer';

export const ADMIN_ROLE = 'ADMIN';
export const CUSTOMER_ROLE = 'CUSTOMER';

interface RoutePolicy {
  /** Upper-case HTTP method, or '*' for any. */
  method: string;
  /** Matched against the normalised (lower-case, no query, no trailing slash) path. */
  path: RegExp;
  access: Access;
}

// First match wins. Anything not listed falls through to DEFAULT_ACCESS (secure by default).
const POLICIES: readonly RoutePolicy[] = [
  { method: 'OPTIONS', path: /^\/.*$/, access: 'public' },
  { method: 'GET', path: /^\/(health|livez|readyz)$/, access: 'public' },
  // The product catalog is public: anonymous visitors may browse and view products, and an img
  // tag loads a product photo without a token.
  { method: 'GET', path: /^\/api\/products$/, access: 'public' },
  { method: 'GET', path: /^\/api\/products\/[^/]+$/, access: 'public' },
  { method: 'GET', path: /^\/api\/products\/[^/]+\/image$/, access: 'public' },
  // The wake-up dialog polls these before anyone can sign in.
  { method: 'GET', path: /^\/api\/status\/[^/]+$/, access: 'public' },
  { method: 'POST', path: /^\/api\/orders\/[^/]+\/ship$/, access: 'admin' },
  { method: 'POST', path: /^\/api\/orders\/[^/]+\/deliver$/, access: 'admin' },
  { method: 'POST', path: /^\/api\/orders$/, access: 'customer' },
  { method: 'POST', path: /^\/api\/coupons$/, access: 'admin' },
  { method: 'GET', path: /^\/api\/coupons$/, access: 'admin' },
  { method: '*', path: /^\/api\/admin(\/.*)?$/, access: 'admin' },
  // Any signed-in user manages their own profile (keyed by the token subject).
  { method: 'GET', path: /^\/api\/account\/profile$/, access: 'authenticated' },
  { method: 'PUT', path: /^\/api\/account\/profile$/, access: 'authenticated' },
];

export const DEFAULT_ACCESS: Access = 'authenticated';

// Express routes case-insensitively and ignores a trailing slash, so the policy lookup has to
// see the same path the router will; otherwise "/API/ADMIN/..." would dodge an admin rule.
export function normalisePath(rawUrl: string): string {
  const withoutQuery = rawUrl.split(/[?#]/, 1)[0] ?? '';
  let path: string;
  try {
    path = decodeURIComponent(withoutQuery);
  } catch {
    path = withoutQuery;
  }
  path = path.toLowerCase().replace(/\/{2,}/g, '/');
  let end = path.length;
  while (end > 1 && path[end - 1] === '/') {
    end--;
  }
  return path.slice(0, end);
}

export function accessFor(method: string, rawUrl: string): Access {
  // Express answers HEAD with the GET handler, so HEAD has to get the GET rule too.
  const upper = method.toUpperCase();
  const m = upper === 'HEAD' ? 'GET' : upper;
  const path = normalisePath(rawUrl);
  const match = POLICIES.find(
    (p) => (p.method === '*' || p.method === m) && p.path.test(path),
  );
  return match?.access ?? DEFAULT_ACCESS;
}
