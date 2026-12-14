/**
 * Architecture rules for the monolith, checked by `npm run arch-check` in the commit stage.
 * Layers as they exist: src/app (pages and api routes) and src/components are the outer layers;
 * src/lib is the shared core (db, services, auth, storefront api client) beneath them.
 */
module.exports = {
  forbidden: [
    {
      name: 'lib-does-not-depend-on-app-or-components',
      comment: 'src/lib is the core: pages, routes and components depend on it, never the reverse',
      severity: 'error',
      from: { path: '^src/lib' },
      to: { path: '^src/(app|components)' },
    },
    {
      name: 'components-do-not-depend-on-app',
      comment: 'components are reusable building blocks, they do not know the pages or routes using them',
      severity: 'error',
      from: { path: '^src/components' },
      to: { path: '^src/app' },
    },
    {
      name: 'components-do-not-reach-the-database',
      comment: 'components render; data access goes through the api routes or lib services',
      severity: 'error',
      from: { path: '^src/components' },
      to: { path: '^src/lib/db' },
    },
    {
      name: 'pages-do-not-reach-the-database',
      comment: 'pages (anything but a route.ts handler) read through the storefront api client; only api routes and lib services touch the db',
      severity: 'error',
      from: { path: '^src/app/(?!api/)', pathNot: '/route\\.ts$' },
      to: { path: '^src/lib/db' },
    },
    {
      name: 'api-routes-do-not-depend-on-components',
      comment: 'a REST route has nothing to do with React components',
      severity: 'error',
      from: { path: '^src/app/api' },
      to: { path: '^src/components' },
    },
    {
      name: 'no-circular',
      severity: 'error',
      from: {},
      to: { circular: true },
    },
  ],
  options: {
    doNotFollow: { path: 'node_modules' },
    exclude: { path: '\\.(spec|test)\\.ts$|^src/__tests__' },
    tsConfig: { fileName: 'tsconfig.json' },
    tsPreCompilationDeps: false,
  },
};
