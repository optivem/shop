import * as http from 'node:http';
import type { AddressInfo } from 'node:net';
import type { ConfigService } from '@nestjs/config';
import { PaymentGateway } from './payment.gateway';
import { PaymentUnavailableException } from '../../exceptions/payment-unavailable.exception';

// A real HTTP server stands in for the payment provider, so the gateway's fetch, timeout and breaker
// all run for real.
type Handler = (res: http.ServerResponse) => void;

describe('PaymentGateway', () => {
  let server: http.Server;
  let handler: Handler;
  let requests: number;
  let lastPath: string | undefined;
  let lastMethod: string | undefined;
  let lastBody: string;
  let paymentGateway: PaymentGateway;

  beforeEach(async () => {
    requests = 0;
    lastBody = '';
    server = http.createServer((req, res) => {
      requests++;
      lastPath = req.url;
      lastMethod = req.method;
      let body = '';
      req.on('data', (chunk: Buffer) => (body += chunk.toString()));
      req.on('end', () => {
        lastBody = body;
        handler(res);
      });
    });
    await new Promise<void>((resolve) => server.listen(0, resolve));
    const { port } = server.address() as AddressInfo;
    const config: Record<string, string> = {
      PAYMENT_API_URL: `http://localhost:${port}`,
      EXTERNAL_TIMEOUT_MS: '100',
    };
    const configService = {
      get: (key: string, defaultValue?: string) => config[key] ?? defaultValue,
    } as unknown as ConfigService;
    paymentGateway = new PaymentGateway(configService);
  });

  afterEach(async () => {
    server.closeAllConnections();
    await new Promise<void>((resolve) => server.close(() => resolve()));
  });

  const respond =
    (status: number, body: unknown = {}): Handler =>
    (res) => {
      res.writeHead(status, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify(body));
    };

  it('posts the amount and token and returns an approved payment', async () => {
    handler = respond(200, {
      status: 'APPROVED',
      paymentReference: 'PAY-1',
      amount: 21.5,
      reason: null,
      extra: 'ignored',
    });
    const result = await paymentGateway.pay(21.5, 'tok_approved');
    expect(result.status).toBe('APPROVED');
    expect(result.paymentReference).toBe('PAY-1');
    expect(lastMethod).toBe('POST');
    expect(lastPath).toBe('/api/payments');
    expect(JSON.parse(lastBody)).toEqual({
      amount: 21.5,
      paymentToken: 'tok_approved',
    });
  });

  it('returns a declined payment as an answer', async () => {
    handler = respond(200, { status: 'DECLINED', reason: 'Card declined' });
    await expect(paymentGateway.pay(10, 'tok_declined')).resolves.toMatchObject(
      { status: 'DECLINED' },
    );
  });

  it('reports the provider as unavailable on a 5xx, without retrying', async () => {
    handler = respond(503);
    await expect(paymentGateway.pay(10, 'tok_unavailable')).rejects.toThrow(
      PaymentUnavailableException,
    );
    expect(requests).toBe(1);
  });

  it('reports the provider as unavailable on a malformed answer', async () => {
    handler = respond(200, { paymentReference: 'PAY-1' });
    await expect(paymentGateway.pay(10, 'tok_approved')).rejects.toThrow(
      PaymentUnavailableException,
    );
  });

  it('reports the provider as unavailable when it does not answer in time', async () => {
    handler = () => undefined;
    await expect(paymentGateway.pay(10, 'tok_approved')).rejects.toThrow(
      PaymentUnavailableException,
    );
    expect(requests).toBe(1);
  });
});
