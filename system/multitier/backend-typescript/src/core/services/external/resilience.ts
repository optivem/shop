import type { ConfigService } from '@nestjs/config';
import {
  ExponentialBackoff,
  SamplingBreaker,
  TaskCancelledError,
  TimeoutStrategy,
  circuitBreaker,
  handleWhen,
  retry,
  timeout,
  wrap,
} from 'cockatiel';
import { HttpStatusError } from './fetch-json';

const DEFAULT_TIMEOUT_MS = '2000';
const DEFAULT_BREAKER_HALF_OPEN_AFTER_MS = '10000';

// Retry: 3 attempts in total, exponential backoff from 200ms with decorrelated jitter.
const RETRIES = 2;
const BACKOFF_INITIAL_DELAY_MS = 200;
const BACKOFF_MAX_DELAY_MS = 2000;

// Breaker: opens when more than half of at least 5 calls in the last 10s failed.
const BREAKER_FAILURE_THRESHOLD = 0.5;
const BREAKER_SAMPLING_DURATION_MS = 10_000;
const BREAKER_MINIMUM_CALLS = 5;

// Stub stacks only (the same variables the Java backends read): the failure-rate threshold in percent and the number
// of half-open trial calls. The outage request's last retry can take a trial permit as the breaker half-opens, so the
// next page's concurrent ERP calls need more than one permit; with a 100% threshold a single good trial among them
// still closes the breaker. Cockatiel needs a threshold below 1, so 100% becomes 99.9%.
const BREAKER_MAX_THRESHOLD = 0.999;

export interface ResilienceOptions {
  timeoutMs: number;
  halfOpenAfterMs: number;
  /** Share of calls that must fail to open the breaker, 0 to 1 exclusive. */
  failureThreshold: number;
  /** Half-open trial calls; unset keeps cockatiel's single trial call. */
  halfOpenCalls?: number;
}

/** An outbound call; it must pass the signal to fetch so a timed-out attempt really aborts. */
export type ExternalCall<T> = (signal: AbortSignal) => Promise<T>;

export type IdempotentCallPolicy = <T>(call: ExternalCall<T>) => Promise<T>;

export function resilienceOptionsFrom(
  configService: ConfigService,
): ResilienceOptions {
  return {
    timeoutMs: positiveInteger(
      'EXTERNAL_TIMEOUT_MS',
      configService.get<string>('EXTERNAL_TIMEOUT_MS', DEFAULT_TIMEOUT_MS),
    ),
    halfOpenAfterMs: positiveInteger(
      'EXTERNAL_BREAKER_HALF_OPEN_AFTER_MS',
      configService.get<string>(
        'EXTERNAL_BREAKER_HALF_OPEN_AFTER_MS',
        DEFAULT_BREAKER_HALF_OPEN_AFTER_MS,
      ),
    ),
    failureThreshold: failureThresholdFrom(
      configService.get<string>(
        'RESILIENCE_CIRCUITBREAKER_FAILURERATETHRESHOLD',
      ),
    ),
    halfOpenCalls: optionalPositiveInteger(
      'RESILIENCE_CIRCUITBREAKER_PERMITTEDCALLSINHALFOPENSTATE',
      configService.get<string>(
        'RESILIENCE_CIRCUITBREAKER_PERMITTEDCALLSINHALFOPENSTATE',
      ),
    ),
  };
}

/**
 * Timeout per attempt, retry and a circuit breaker for one external system. Only for idempotent
 * calls (GETs), since a failed attempt is retried. Timeouts, network errors and 5xx count as
 * failures; 4xx and malformed responses are answers, so they are neither retried nor counted.
 */
export function idempotentCallPolicy(
  options: ResilienceOptions,
): IdempotentCallPolicy {
  // An open breaker (BrokenCircuitError) is not transient, so it fails fast instead of retrying.
  const retryPolicy = retry(handleWhen(isTransient), {
    maxAttempts: RETRIES,
    backoff: new ExponentialBackoff({
      initialDelay: BACKOFF_INITIAL_DELAY_MS,
      maxDelay: BACKOFF_MAX_DELAY_MS,
    }),
  });
  const breakerPolicy = breakerPolicyFor(options);
  const timeoutPolicy = timeout(options.timeoutMs, TimeoutStrategy.Aggressive);
  const policy = wrap(retryPolicy, breakerPolicy, timeoutPolicy);
  return <T>(call: ExternalCall<T>) =>
    policy.execute(({ signal }) => call(signal));
}

/**
 * Timeout per attempt and a circuit breaker, but no retry: for a call that asks the external system
 * to do something (a POST, such as taking a payment). A timeout does not say whether the first attempt
 * went through, and a second one could do it twice. An outage is still counted by the breaker.
 */
export function nonIdempotentCallPolicy(
  options: ResilienceOptions,
): IdempotentCallPolicy {
  const policy = wrap(
    breakerPolicyFor(options),
    timeout(options.timeoutMs, TimeoutStrategy.Aggressive),
  );
  return <T>(call: ExternalCall<T>) =>
    policy.execute(({ signal }) => call(signal));
}

function breakerPolicyFor(options: ResilienceOptions) {
  return circuitBreaker(handleWhen(isTransient), {
    halfOpenAfter: options.halfOpenAfterMs,
    ...(options.halfOpenCalls === undefined
      ? {}
      : {
          halfOpenSampling: {
            calls: options.halfOpenCalls,
            threshold: options.failureThreshold,
          },
        }),
    breaker: new SamplingBreaker({
      threshold: options.failureThreshold,
      duration: BREAKER_SAMPLING_DURATION_MS,
      minimumRps: BREAKER_MINIMUM_CALLS / (BREAKER_SAMPLING_DURATION_MS / 1000),
    }),
  });
}

function isTransient(error: unknown): boolean {
  if (error instanceof TaskCancelledError) {
    return true;
  }
  if (error instanceof HttpStatusError) {
    return error.status >= 500;
  }
  // fetch reports an unreachable host or a dropped connection as a TypeError, an abort by name.
  return (
    error instanceof TypeError ||
    (error instanceof Error &&
      (error.name === 'AbortError' || error.name === 'TimeoutError'))
  );
}

function failureThresholdFrom(percent: string | undefined): number {
  const key = 'RESILIENCE_CIRCUITBREAKER_FAILURERATETHRESHOLD';
  if (percent === undefined || percent === '') {
    return BREAKER_FAILURE_THRESHOLD;
  }
  const parsed = positiveInteger(key, percent);
  if (parsed > 100) {
    throw new Error(
      `${key} must be a percentage from 1 to 100, got: ${percent}`,
    );
  }
  return Math.min(parsed / 100, BREAKER_MAX_THRESHOLD);
}

function optionalPositiveInteger(
  key: string,
  value: string | undefined,
): number | undefined {
  return value === undefined || value === ''
    ? undefined
    : positiveInteger(key, value);
}

function positiveInteger(key: string, value: string): number {
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed <= 0) {
    throw new Error(`${key} must be a positive integer, got: ${value}`);
  }
  return parsed;
}
