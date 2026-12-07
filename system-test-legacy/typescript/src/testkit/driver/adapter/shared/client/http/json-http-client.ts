import { type Result, success, failure } from '../../../../../common/result.js';
import type { BearerTokenSource } from './bearer-token-source.js';

// Builds the client's error type from a failed response; body is undefined when it is not JSON.
export type ErrorMapper<E> = (status: number, body: unknown, headers: Headers) => E;

const PLATFORM_ERROR_STATUSES: ReadonlySet<number> = new Set([502, 503, 504]);
const MAX_PLATFORM_RETRIES = 2;
const PLATFORM_RETRY_BACKOFF_MS = 3000;
const MAX_RETRY_DELAY_MS = 30000;
const MAX_LOGGED_BODY = 500;

// A 502/503/504 whose body is not the app's JSON is a platform error page (load balancer, front end).
function isPlatformError(status: number, contentType: string | null, body: string | null): boolean {
  if (!PLATFORM_ERROR_STATUSES.has(status)) {
    return false;
  }
  if (!contentType?.toLowerCase().includes('json') || !body?.trim()) {
    return true;
  }
  try {
    JSON.parse(body);
    return false;
  } catch {
    return true;
  }
}

// Retry-After (seconds or HTTP date) wins over the backoff; capped so a test never hangs.
function retryDelayMs(retryAfter: string | null, retryNumber: number): number {
  let delay = PLATFORM_RETRY_BACKOFF_MS * retryNumber;
  const value = retryAfter?.trim();
  if (value) {
    if (/^\d+$/.test(value)) {
      delay = Number(value) * 1000;
    } else if (!Number.isNaN(Date.parse(value))) {
      delay = Date.parse(value) - Date.now();
    }
  }
  return Math.min(Math.max(delay, 0), MAX_RETRY_DELAY_MS);
}

function truncate(body: string): string {
  return body.length > MAX_LOGGED_BODY ? `${body.slice(0, MAX_LOGGED_BODY)}...` : body;
}

export class JsonHttpClient<E> {
  constructor(
    private readonly baseUrl: string,
    private readonly toError: ErrorMapper<E>,
    private readonly tokenSource?: BearerTokenSource,
  ) {}

  async get<T>(path: string): Promise<Result<T, E>> {
    const response = await this.doGet(path);
    return this.handleResponse<T>(response);
  }

  async post<T>(path: string, body?: unknown, headers: Record<string, string> = {}): Promise<Result<T, E>> {
    return this.handleResponse<T>(await this.doPost(path, body, headers));
  }

  async put<T>(path: string, body?: unknown): Promise<Result<T, E>> {
    const response = await this.send(path, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', ...(await this.authHeaders()) },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    return this.handleResponse<T>(response);
  }

  async getVoid(path: string): Promise<Result<void, E>> {
    const response = await this.doGet(path);
    return response.ok ? success(undefined) : failure(await this.readError(response));
  }

  async postVoid(path: string, body?: unknown): Promise<Result<void, E>> {
    const response = await this.doPost(path, body);
    return response.ok ? success(undefined) : failure(await this.readError(response));
  }

  private async doGet(path: string): Promise<Response> {
    return this.send(path, { headers: await this.authHeaders() });
  }

  private async doPost(path: string, body: unknown, headers: Record<string, string> = {}): Promise<Response> {
    return this.send(path, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...headers, ...(await this.authHeaders()) },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  }

  private async send(path: string, init: RequestInit): Promise<Response> {
    const url = `${this.baseUrl}${path}`;
    const label = `${init.method ?? 'GET'} ${url}`;
    for (let retry = 0; ; retry++) {
      const response = await fetch(url, init);
      if (!PLATFORM_ERROR_STATUSES.has(response.status)) {
        return response;
      }
      const body = await response.clone().text();
      if (!isPlatformError(response.status, response.headers.get('Content-Type'), body)) {
        return response;
      }
      if (retry >= MAX_PLATFORM_RETRIES) {
        throw new Error(
          `Platform error: HTTP ${response.status} from ${label} persisted after ${MAX_PLATFORM_RETRIES} retries (not the app's JSON response). Response body: ${truncate(body)}`,
        );
      }
      const delay = retryDelayMs(response.headers.get('Retry-After'), retry + 1);
      console.warn(`[JsonHttpClient] platform error HTTP ${response.status} from ${label}, retry ${retry + 1}/${MAX_PLATFORM_RETRIES} in ${delay} ms`);
      await new Promise((resolve) => setTimeout(resolve, delay));
    }
  }

  private async authHeaders(): Promise<Record<string, string>> {
    const token = await this.tokenSource?.();
    return token ? { Authorization: `Bearer ${token}` } : {};
  }

  private async handleResponse<T>(response: Response): Promise<Result<T, E>> {
    if (response.ok) {
      const data = (await response.json()) as T;
      return success(data);
    }
    return failure(await this.readError(response));
  }

  private async readError(response: Response): Promise<E> {
    const body: unknown = await response.json().catch(() => undefined);
    return this.toError(response.status, body, response.headers);
  }
}
