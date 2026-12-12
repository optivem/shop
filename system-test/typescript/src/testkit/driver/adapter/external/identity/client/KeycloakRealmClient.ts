import { type Result, success, failure } from '../../../../../common/result.js';

const MAX_BODY_IN_MESSAGE = 300;
const TIMEOUT_MS = 30_000;
// A scale-to-zero Keycloak can answer the wake-up probe and still time out a request seconds later while it settles.
const MAX_ATTEMPTS = 3;
const RETRY_PAUSE_MS = 5_000;

/**
 * A realm's public endpoints, which need no sign-in. Separate from KeycloakAdminClient, so checking that
 * Keycloak is up never needs admin credentials.
 */
export class KeycloakRealmClient {
  private readonly baseUrl: string;

  constructor(keycloakBaseUrl: string, private readonly realm: string) {
    this.baseUrl = keycloakBaseUrl.replace(/\/+$/, '');
  }

  /**
   * The realm's OpenID discovery document answers 200 once Keycloak has finished bootstrapping and serves the
   * realm; during the bootstrap it answers 503. A timeout, a connection failure or a 503 is retried, up to
   * MAX_ATTEMPTS attempts.
   */
  async checkHealth(): Promise<Result<void, string>> {
    let attempt = await this.attemptHealthCheck();
    for (let i = 1; i < MAX_ATTEMPTS && attempt.retryable; i++) {
      await new Promise((resolve) => setTimeout(resolve, RETRY_PAUSE_MS));
      attempt = await this.attemptHealthCheck();
    }
    return attempt.result;
  }

  private async attemptHealthCheck(): Promise<{ result: Result<void, string>; retryable: boolean }> {
    const url = `${this.baseUrl}/realms/${this.realm}/.well-known/openid-configuration`;
    let response: Response;
    try {
      response = await fetch(url, { signal: AbortSignal.timeout(TIMEOUT_MS) });
    } catch (e) {
      const reason = e instanceof Error ? e.message : String(e);
      return { result: failure(`Keycloak at ${url} could not be reached after ${MAX_ATTEMPTS} attempts: ${reason}`), retryable: true };
    }
    if (response.ok) return { result: success(undefined), retryable: false };
    const hint = response.status === 503 ? ' (503: Keycloak is still bootstrapping)' : '';
    const body = (await response.text()).slice(0, MAX_BODY_IN_MESSAGE);
    return {
      result: failure(`Keycloak realm ${this.realm} at ${url} answered HTTP ${response.status}${hint}: ${body}`),
      retryable: response.status === 503,
    };
  }
}
