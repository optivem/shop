import { test, expect } from '@playwright/test';
import { createServer, type Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import { JsonHttpClient } from '../../../src/testkit/driver/adapter/shared/client/http/json-http-client.js';

const PLATFORM_PAGE = "<html><body>502. That's an error. Please try again in 30 seconds.</body></html>";
const APP_PROBLEM = '{"status":502,"detail":"Upstream failed"}';

interface Reply {
  status: number;
  contentType: string;
  body: string;
}

interface TestError {
  status: number;
  detail?: string;
}

const toError = (status: number, body: unknown): TestError => ({
  status,
  detail: (body as { detail?: string } | undefined)?.detail,
});

async function startServer(replies: Reply[]): Promise<{ server: Server; client: JsonHttpClient<TestError>; hits: () => number }> {
  let hits = 0;
  const server = createServer((_req, res) => {
    const reply = replies[Math.min(hits, replies.length - 1)]!;
    hits++;
    res.writeHead(reply.status, { 'Content-Type': reply.contentType, 'Retry-After': '0' });
    res.end(reply.body);
  });
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address() as AddressInfo;
  return { server, client: new JsonHttpClient<TestError>(`http://127.0.0.1:${port}`, toError), hits: () => hits };
}

test.describe('JsonHttpClient platform error retry', () => {
  let server: Server | undefined;

  test.afterEach(async () => {
    await new Promise((resolve) => server?.close(resolve) ?? resolve(undefined));
    server = undefined;
  });

  test('platform error page is retried', async () => {
    const started = await startServer([
      { status: 502, contentType: 'text/html', body: PLATFORM_PAGE },
      { status: 200, contentType: 'application/json', body: '{"id":"1"}' },
    ]);
    server = started.server;

    const result = await started.client.get<{ id: string }>('/orders/1');

    expect(result.success).toBe(true);
    expect(result.success && result.value.id).toBe('1');
    expect(started.hits()).toBe(2);
  });

  test('app error is not retried', async () => {
    const started = await startServer([{ status: 502, contentType: 'application/problem+json', body: APP_PROBLEM }]);
    server = started.server;

    const result = await started.client.get<{ id: string }>('/orders/1');

    expect(result.success).toBe(false);
    expect(!result.success && result.error.detail).toBe('Upstream failed');
    expect(started.hits()).toBe(1);
  });

  test('persistent platform error fails naming the platform error and status', async () => {
    const started = await startServer([{ status: 503, contentType: 'text/html', body: PLATFORM_PAGE }]);
    server = started.server;

    await expect(started.client.post('/orders', { sku: 'A' })).rejects.toThrow('Platform error: HTTP 503');
    expect(started.hits()).toBe(3);
  });
});
