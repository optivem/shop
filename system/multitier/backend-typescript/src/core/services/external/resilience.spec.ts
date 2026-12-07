import type { ConfigService } from '@nestjs/config';
import { BrokenCircuitError } from 'cockatiel';
import { HttpStatusError } from './fetch-json';
import { idempotentCallPolicy, resilienceOptionsFrom } from './resilience';

const configOf = (config: Record<string, string>): ConfigService =>
  ({
    get: (key: string, defaultValue?: string) => config[key] ?? defaultValue,
  }) as unknown as ConfigService;

describe('resilienceOptionsFrom', () => {
  it('keeps the production breaker without the stub overrides', () => {
    const options = resilienceOptionsFrom(configOf({}));
    expect(options.failureThreshold).toBe(0.5);
    expect(options.halfOpenCalls).toBeUndefined();
  });

  it("reads the stub overrides the Java backends read, 100% being just below cockatiel's limit of 1", () => {
    const options = resilienceOptionsFrom(
      configOf({
        RESILIENCE_CIRCUITBREAKER_FAILURERATETHRESHOLD: '100',
        RESILIENCE_CIRCUITBREAKER_PERMITTEDCALLSINHALFOPENSTATE: '20',
      }),
    );
    expect(options.failureThreshold).toBeCloseTo(0.999);
    expect(options.halfOpenCalls).toBe(20);
  });

  it('rejects a threshold above 100 percent', () => {
    expect(() =>
      resilienceOptionsFrom(
        configOf({ RESILIENCE_CIRCUITBREAKER_FAILURERATETHRESHOLD: '101' }),
      ),
    ).toThrow('percentage');
  });
});

describe('idempotentCallPolicy with the stub overrides', () => {
  const failing = () =>
    Promise.reject(new HttpStatusError('http://erp/products', 503, ''));

  it('half-opens with enough trial calls for two concurrent callers, and one good trial among them keeps it closed', async () => {
    const policy = idempotentCallPolicy({
      timeoutMs: 1000,
      halfOpenAfterMs: 300,
      failureThreshold: 0.999,
      halfOpenCalls: 20,
    });
    // Failing calls (each retried) until the breaker opens; it must open within a few of them.
    let opened = false;
    for (let i = 0; i < 10 && !opened; i++) {
      opened = await policy(failing).then(
        () => false,
        (error: unknown) => error instanceof BrokenCircuitError,
      );
    }
    expect(opened).toBe(true);

    await new Promise((resolve) => setTimeout(resolve, 400));
    const results = await Promise.all([
      policy(() => Promise.resolve('catalog')),
      policy(() => Promise.resolve('product')),
    ]);
    expect(results).toEqual(['catalog', 'product']);
  });
});
