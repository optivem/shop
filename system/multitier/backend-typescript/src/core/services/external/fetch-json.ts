import { type ClassConstructor, plainToInstance } from 'class-transformer';
import { validate } from 'class-validator';

export class HttpStatusError extends Error {
  constructor(
    readonly url: string,
    readonly status: number,
    readonly body: string,
  ) {
    super(`HTTP ${status} from ${url}. Response: ${body}`);
    this.name = 'HttpStatusError';
  }
}

export class MalformedResponseError extends Error {
  constructor(url: string, detail: string) {
    super(`Malformed response from ${url}: ${detail}`);
    this.name = 'MalformedResponseError';
  }
}

// GETs JSON and validates it against the response class's class-validator decorators, so a malformed
// response fails here, naming the URL, instead of as a TypeError further down.
export async function fetchJson<T extends object>(
  url: string,
  responseType: ClassConstructor<T>,
  signal: AbortSignal,
): Promise<T> {
  const response = await fetch(url, { signal });
  return readJsonObject(url, response, responseType);
}

// POSTs a JSON body and validates the JSON answer like fetchJson. Only the expected status (200 unless
// the caller names another) is an answer; any other status is an HttpStatusError.
export async function postJson<T extends object>(
  url: string,
  requestBody: unknown,
  responseType: ClassConstructor<T>,
  signal: AbortSignal,
  expectedStatus = 200,
  headers: Record<string, string> = {},
): Promise<T> {
  const response = await fetch(url, {
    method: 'POST',
    signal,
    headers: { 'Content-Type': 'application/json', ...headers },
    body: JSON.stringify(requestBody),
  });
  if (response.status !== expectedStatus) {
    throw new HttpStatusError(url, response.status, await response.text());
  }
  return readJsonObject(url, response, responseType);
}

async function readJsonObject<T extends object>(
  url: string,
  response: Response,
  responseType: ClassConstructor<T>,
): Promise<T> {
  if (!response.ok) {
    throw new HttpStatusError(url, response.status, await response.text());
  }

  const body: unknown = await response.json();
  if (typeof body !== 'object' || body === null || Array.isArray(body)) {
    throw new MalformedResponseError(url, 'expected a JSON object');
  }
  const instance = plainToInstance(responseType, body);
  const errors = await validate(instance);
  if (errors.length > 0) {
    const detail = errors
      .flatMap((error) => Object.values(error.constraints ?? {}))
      .join('; ');
    throw new MalformedResponseError(url, detail);
  }
  return instance;
}

// GETs a JSON array and validates every element against the element class's decorators.
export async function fetchJsonArray<T extends object>(
  url: string,
  elementType: ClassConstructor<T>,
  signal: AbortSignal,
): Promise<T[]> {
  const response = await fetch(url, { signal });
  if (!response.ok) {
    throw new HttpStatusError(url, response.status, await response.text());
  }

  const body: unknown = await response.json();
  if (!Array.isArray(body)) {
    throw new MalformedResponseError(url, 'expected a JSON array');
  }
  const instances: T[] = [];
  for (const element of body) {
    if (typeof element !== 'object' || element === null) {
      throw new MalformedResponseError(
        url,
        'expected an array of JSON objects',
      );
    }
    const instance = plainToInstance(elementType, element as object);
    const errors = await validate(instance);
    if (errors.length > 0) {
      const detail = errors
        .flatMap((error) => Object.values(error.constraints ?? {}))
        .join('; ');
      throw new MalformedResponseError(url, detail);
    }
    instances.push(instance);
  }
  return instances;
}

// GETs a binary body (e.g. an image) with its content type.
export async function fetchBinary(
  url: string,
  signal: AbortSignal,
): Promise<{ content: Buffer; contentType: string }> {
  const response = await fetch(url, { signal });
  if (!response.ok) {
    throw new HttpStatusError(url, response.status, await response.text());
  }
  return {
    content: Buffer.from(await response.arrayBuffer()),
    contentType:
      response.headers.get('content-type') ?? 'application/octet-stream',
  };
}

export function isNotFound(error: unknown): boolean {
  return error instanceof HttpStatusError && error.status === 404;
}

export function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : String(error);
}
