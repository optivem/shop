/**
 * Architecture rules for the backend, checked by `npm run arch-check` in the commit stage.
 * Layers as they exist: src/core (entities, dtos, exceptions, repositories, services) is the
 * centre; src/api (controllers, interceptors, security), src/auth and src/config are the outer layers.
 */
module.exports = {
  forbidden: [
    {
      name: 'core-does-not-depend-on-api-or-config',
      comment:
        'core is the centre: controllers and configuration depend on it, never the reverse',
      severity: 'error',
      from: { path: '^src/core' },
      to: { path: '^src/(api|config)' },
    },
    {
      name: 'core-depends-on-auth-only-for-current-user',
      comment:
        'the one accepted dependency of core on auth is the CurrentUser type',
      severity: 'error',
      from: { path: '^src/core' },
      to: { path: '^src/auth', pathNot: '^src/auth/current-user\\.ts$' },
    },
    {
      name: 'entities-are-the-innermost-layer',
      comment:
        'entities depend on dtos and their own helpers, never on services or repositories',
      severity: 'error',
      from: { path: '^src/core/entities' },
      to: { path: '^src/core/(services|repositories)' },
    },
    {
      name: 'dtos-do-not-depend-on-services-or-repositories',
      severity: 'error',
      from: { path: '^src/core/dtos' },
      to: { path: '^src/core/(services|repositories)' },
    },
    {
      name: 'api-does-not-reach-persistence',
      comment:
        'controllers go through services and dtos, never straight to entities or repositories',
      severity: 'error',
      from: { path: '^src/api' },
      to: { path: '^src/core/(entities|repositories)' },
    },
    {
      name: 'auth-does-not-depend-on-api-or-core-services',
      severity: 'error',
      from: { path: '^src/auth' },
      to: { path: '^src/(api|core/services|core/repositories)' },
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
    exclude: { path: '\\.spec\\.ts$' },
    tsConfig: { fileName: 'tsconfig.json' },
    tsPreCompilationDeps: false,
  },
};
