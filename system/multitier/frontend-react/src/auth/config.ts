// OIDC settings resolved at runtime from /config.js (container env vars), with local defaults.

function trimTrailingSlashes(value: string): string {
  let end = value.length;
  while (end > 0 && value[end - 1] === '/') end--;
  return value.slice(0, end);
}

export interface AuthConfig {
  keycloakUrl: string;
  realm: string;
  clientId: string;
}

interface RuntimeConfig {
  keycloakUrl?: string;
  keycloakRealm?: string;
  keycloakClientId?: string;
  /** OTLP/HTTP base URL the browser exports traces to (src/telemetry); empty or absent leaves tracing off. */
  otelExporterOtlpEndpoint?: string;
}

declare global {
  interface Window {
    __APP_CONFIG__?: RuntimeConfig;
  }
}

// An empty value counts as unset, so this is deliberately not `??`.
function valueOrDefault(value: string | undefined, fallback: string): string {
  return value !== undefined && value !== '' ? value : fallback;
}

/**
 * Resolves the auth settings, or undefined when authentication is disabled (no Keycloak URL configured).
 * The local Keycloak defaults apply only under the Vite dev server.
 */
export function getAuthConfig(
  runtime: RuntimeConfig | undefined = globalThis.window.__APP_CONFIG__,
  useDevDefaults: boolean = import.meta.env.DEV,
): AuthConfig | undefined {
  // VITE_KEYCLOAK_URL points the dev server at another language's local Keycloak (gh optivem system start --ui-dev).
  const devKeycloakUrl = valueOrDefault(import.meta.env.VITE_KEYCLOAK_URL, 'http://localhost:8191');
  const keycloakUrl = valueOrDefault(runtime?.keycloakUrl, useDevDefaults ? devKeycloakUrl : '');
  if (keycloakUrl === '') return undefined;
  return {
    keycloakUrl: trimTrailingSlashes(keycloakUrl),
    realm: valueOrDefault(runtime?.keycloakRealm, 'shop'),
    clientId: valueOrDefault(runtime?.keycloakClientId, 'shop-frontend'),
  };
}

export function getAuthority(config: AuthConfig): string {
  return `${config.keycloakUrl}/realms/${config.realm}`;
}
