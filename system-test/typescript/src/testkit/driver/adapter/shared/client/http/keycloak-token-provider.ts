import type { TestUser } from './test-user.js';

const CLIENT_ID = 'shop-system-test';
const EXPIRY_MARGIN_MS = 30_000;
const DEFAULT_EXPIRES_IN_SECONDS = 60;
const MAX_ATTEMPTS = 3;
const RETRY_DELAY_MS = 500;

/** A failure worth retrying; after the last attempt it surfaces as is. */
class TransientTokenError extends Error {}

interface CachedToken {
  value: string;
  expiresAt: number;
}

/**
 * Acquires access tokens with the password grant (test realm only). Tokens are cached per
 * Keycloak instance and user for the lifetime of the process and refreshed shortly before expiry.
 * A transport failure or a 5xx is retried a few times, since Keycloak can drop connections under
 * parallel test load; a 4xx (e.g. bad credentials) is a definitive answer and fails at once.
 */
export class KeycloakTokenProvider {
  private static readonly providers = new Map<string, KeycloakTokenProvider>();

  private readonly tokenUrl: string;
  private readonly cache = new Map<string, Promise<CachedToken>>();

  private constructor(keycloakBaseUrl: string) {
    this.tokenUrl = `${trimTrailingSlashes(keycloakBaseUrl)}/realms/shop/protocol/openid-connect/token`;
  }

  static forBaseUrl(keycloakBaseUrl: string): KeycloakTokenProvider {
    let provider = KeycloakTokenProvider.providers.get(keycloakBaseUrl);
    if (!provider) {
      provider = new KeycloakTokenProvider(keycloakBaseUrl);
      KeycloakTokenProvider.providers.set(keycloakBaseUrl, provider);
    }
    return provider;
  }

  async getToken(user: TestUser): Promise<string> {
    const cached = this.cache.get(user.username);
    if (cached) {
      const token = await cached.catch(() => undefined);
      if (token && Date.now() < token.expiresAt) return token.value;
    }
    const pending = this.fetchToken(user);
    this.cache.set(user.username, pending);
    try {
      return (await pending).value;
    } catch (e) {
      this.cache.delete(user.username);
      throw e;
    }
  }

  private async fetchToken(user: TestUser): Promise<CachedToken> {
    for (let attempt = 1; ; attempt++) {
      try {
        return await this.fetchTokenOnce(user);
      } catch (e) {
        if (!(e instanceof TransientTokenError) || attempt >= MAX_ATTEMPTS) throw e;
        console.error(`[Keycloak] attempt ${attempt}/${MAX_ATTEMPTS} failed, retrying: ${e.message}`);
        await new Promise((resolve) => setTimeout(resolve, RETRY_DELAY_MS * attempt));
      }
    }
  }

  private async fetchTokenOnce(user: TestUser): Promise<CachedToken> {
    let response: Response;
    try {
      response = await fetch(this.tokenUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: new URLSearchParams({
          grant_type: 'password',
          client_id: CLIENT_ID,
          username: user.username,
          password: user.password,
        }),
      });
    } catch (e) {
      const cause = e instanceof Error && e.cause !== undefined ? ` (${describeCause(e.cause)})` : '';
      throw new TransientTokenError(`Failed to acquire token for ${user.username} from ${this.tokenUrl}: ${String(e)}${cause}`, {
        cause: e,
      });
    }
    if (response.status >= 500) {
      throw new TransientTokenError(
        `Failed to acquire token for ${user.username} from ${this.tokenUrl}: HTTP ${response.status} ${await response.text()}`,
      );
    }
    if (!response.ok) {
      const body = await response.text();
      throw new Error(
        `Failed to acquire token for ${user.username} from ${this.tokenUrl}: HTTP ${response.status} ${body}${lockoutHint(response.status, body)}`,
      );
    }
    const json = (await response.json()) as { access_token: string; expires_in?: number };
    const expiresInMs = (json.expires_in ?? DEFAULT_EXPIRES_IN_SECONDS) * 1000;
    return { value: json.access_token, expiresAt: Date.now() + expiresInMs - EXPIRY_MARGIN_MS };
  }
}

/**
 * Keycloak's brute-force detection reports a locked-out user as a plain 401 `invalid_grant`
 * ("Invalid user credentials"), so the bare response reads like a wrong password.
 */
function lockoutHint(status: number, body: string): string {
  return status === 401 && body.includes('invalid_grant')
    ? " (the user may be temporarily locked out by Keycloak brute-force detection; check the realm's bruteForceProtected setting and its LOGIN_ERROR user_temporarily_disabled events)"
    : '';
}

/** A fetch failure's cause (e.g. ECONNREFUSED), stringified explicitly: an object cause would print as [object Object]. */
function describeCause(cause: unknown): string {
  if (cause instanceof Error) return cause.message;
  if (typeof cause === 'string') return cause;
  return JSON.stringify(cause);
}

/** Authorization header for a test user, or no headers at all when Keycloak is not configured. */
export async function authHeadersFor(keycloakBaseUrl: string | undefined, user: TestUser): Promise<Record<string, string>> {
  if (!keycloakBaseUrl) return {};
  const token = await KeycloakTokenProvider.forBaseUrl(keycloakBaseUrl).getToken(user);
  return { Authorization: `Bearer ${token}` };
}

function trimTrailingSlashes(value: string): string {
  let end = value.length;
  while (end > 0 && value[end - 1] === '/') end--;
  return value.slice(0, end);
}
