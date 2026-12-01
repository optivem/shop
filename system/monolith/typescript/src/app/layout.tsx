import type { Metadata } from "next";
import { cookies } from "next/headers";
import { StorefrontProviders, type SessionUser } from "@/components/StorefrontProviders";
import { ADMIN, CUSTOMER } from "@/lib/auth/policy";
import { SESSION_COOKIE, openSession } from "@/lib/auth/session";
import { CART_COOKIE, parseCart } from "@/lib/storefront/cart-cookie";
import { loadCatalog } from "@/lib/storefront/catalog-server";

// Same-origin state-changing fetch() calls carry a custom header, which the server requires for
// cookie-authenticated API requests (a cross-site request cannot set it without a CORS preflight).
const CSRF_FETCH_SCRIPT = `(function () {
  var originalFetch = window.fetch;
  window.fetch = function (input, init) {
    init = init || {};
    var method = (init.method || 'GET').toUpperCase();
    if (method !== 'GET' && method !== 'HEAD') {
      init.headers = new Headers(init.headers || {});
      init.headers.set('X-Requested-With', 'fetch');
    }
    return originalFetch.call(this, input, init);
  };
})();`;

/**
 * Bootstrap and Manrope (self-hosted copies in public/lib/), the Market tokens, the store shell, then the page
 * styles.
 */
const MARKET_STYLESHEETS = [
  "/lib/bootstrap/css/bootstrap.min.css",
  "/lib/fontsource-manrope/wght.css",
  "/css/market.css",
  "/css/storefront.css",
  "/css/pages-shop.css",
  "/css/pages-orders.css",
  "/css/pages-account.css",
];

export const metadata: Metadata = {
  title: "MyShop",
  description: "MyShop application",
};

export default async function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  const cookieStore = await cookies();
  const session = await openSession(cookieStore.get(SESSION_COOKIE)?.value);
  const user: SessionUser | null = session
    ? {
        username: session.name,
        givenName: session.givenName,
        familyName: session.familyName,
        isAdmin: session.roles.includes(ADMIN),
        canPlaceOrder: session.roles.includes(CUSTOMER),
      }
    : null;
  // The header shows the catalog's categories on every page; an unavailable ERP leaves them out.
  const catalog = await loadCatalog();
  const cart = parseCart(cookieStore.get(CART_COOKIE)?.value);

  return (
    <html lang="en">
      <head>
        <script dangerouslySetInnerHTML={{ __html: CSRF_FETCH_SCRIPT }} />
        {/*
          The Market theme (docs/design/home-redesign/) re-themes Bootstrap through its CSS variables, so it must
          load after Bootstrap. Plain <link>s keep that order (Next's bundled CSS would be emitted before them);
          the files live in public/ and the middleware lets these static folders through.
        */}
        {MARKET_STYLESHEETS.map((href) => (
          <link key={href} href={href} rel="stylesheet" />
        ))}
      </head>
      <body>
        <StorefrontProviders session={user} products={catalog.products} catalogUnavailable={catalog.unavailable} cart={cart}>
          {children}
        </StorefrontProviders>
        <script
          src="/lib/bootstrap/js/bootstrap.bundle.min.js"
          async
        />
      </body>
    </html>
  );
}
