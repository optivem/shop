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
import { envOrDefault } from './env';

const EXTERNAL_TIMEOUT_MS = () => positiveInteger('EXTERNAL_TIMEOUT_MS', envOrDefault('EXTERNAL_TIMEOUT_MS', '2000'));
const EXTERNAL_BREAKER_HALF_OPEN_AFTER_MS = () =>
  positiveInteger('EXTERNAL_BREAKER_HALF_OPEN_AFTER_MS', envOrDefault('EXTERNAL_BREAKER_HALF_OPEN_AFTER_MS', '10000'));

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

/** A non-2xx answer from an external system; 5xx is retried and trips the breaker, 4xx is not. */
export class HttpStatusError extends Error {
  constructor(
    message: string,
    readonly status: number
  ) {
    super(message);
    this.name = 'HttpStatusError';
  }
}

export type ExternalSystem = 'erp' | 'clock' | 'tax' | 'payment' | 'carrier';

/** An outbound call; it must pass the signal to fetch so a timed-out attempt really aborts. */
export type ExternalCall<T> = (signal: AbortSignal) => Promise<T>;

type IdempotentCallPolicy = <T>(call: ExternalCall<T>) => Promise<T>;

// One breaker per external system and kind of call (idempotent or not), shared by every such call in this process.
const policies = new Map<ExternalSystem, IdempotentCallPolicy>();
const nonIdempotentPolicies = new Map<ExternalSystem, IdempotentCallPolicy>();

/**
 * Runs an idempotent call (a GET) to an external system with a timeout per attempt, retry and that
 * system's circuit breaker. Timeouts, network errors and 5xx count as failures; 4xx and malformed
 * responses are answers, so they are neither retried nor counted. An open breaker fails fast with
 * BrokenCircuitError, a timed-out attempt with TaskCancelledError.
 */
export function callIdempotent<T>(system: ExternalSystem, call: ExternalCall<T>): Promise<T> {
  let policy = policies.get(system);
  if (!policy) {
    policy = idempotentCallPolicy();
    policies.set(system, policy);
  }
  return policy(call);
}

/**
 * Runs a call that asks the external system to do something (a POST, such as taking a payment) with a
 * timeout and that system's circuit breaker, but never retries it: a timeout does not say whether the
 * first attempt went through, and a second one could do it twice. An outage is still counted by the breaker.
 */
export function callNonIdempotent<T>(system: ExternalSystem, call: ExternalCall<T>): Promise<T> {
  let policy = nonIdempotentPolicies.get(system);
  if (!policy) {
    policy = nonIdempotentCallPolicy();
    nonIdempotentPolicies.set(system, policy);
  }
  return policy(call);
}

/** Forgets every breaker's state, so each test starts with closed breakers. */
export function resetExternalCallPolicies(): void {
  policies.clear();
  nonIdempotentPolicies.clear();
}

function breakerPolicyFor() {
  const failureThreshold = breakerFailureThreshold();
  return circuitBreaker(handleWhen(isTransient), {
    halfOpenAfter: EXTERNAL_BREAKER_HALF_OPEN_AFTER_MS(),
    ...halfOpenSampling(failureThreshold),
    breaker: new SamplingBreaker({
      threshold: failureThreshold,
      duration: BREAKER_SAMPLING_DURATION_MS,
      minimumRps: BREAKER_MINIMUM_CALLS / (BREAKER_SAMPLING_DURATION_MS / 1000),
    }),
  });
}

function nonIdempotentCallPolicy(): IdempotentCallPolicy {
  const policy = wrap(breakerPolicyFor(), timeout(EXTERNAL_TIMEOUT_MS(), TimeoutStrategy.Aggressive));
  return <T>(call: ExternalCall<T>) => policy.execute(({ signal }) => call(signal));
}

function idempotentCallPolicy(): IdempotentCallPolicy {
  // An open breaker (BrokenCircuitError) is not transient, so it fails fast instead of retrying.
  const retryPolicy = retry(handleWhen(isTransient), {
    maxAttempts: RETRIES,
    backoff: new ExponentialBackoff({ initialDelay: BACKOFF_INITIAL_DELAY_MS, maxDelay: BACKOFF_MAX_DELAY_MS }),
  });
  const breakerPolicy = breakerPolicyFor();
  const timeoutPolicy = timeout(EXTERNAL_TIMEOUT_MS(), TimeoutStrategy.Aggressive);
  const policy = wrap(retryPolicy, breakerPolicy, timeoutPolicy);
  return <T>(call: ExternalCall<T>) => policy.execute(({ signal }) => call(signal));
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
    (error instanceof Error && (error.name === 'AbortError' || error.name === 'TimeoutError'))
  );
}

function breakerFailureThreshold(): number {
  const key = 'RESILIENCE_CIRCUITBREAKER_FAILURERATETHRESHOLD';
  const percent = process.env[key];
  if (percent === undefined || percent === '') {
    return BREAKER_FAILURE_THRESHOLD;
  }
  const parsed = positiveInteger(key, percent);
  if (parsed > 100) {
    throw new Error(`${key} must be a percentage from 1 to 100, got: ${percent}`);
  }
  return Math.min(parsed / 100, BREAKER_MAX_THRESHOLD);
}

function halfOpenSampling(threshold: number): { halfOpenSampling?: { calls: number; threshold: number } } {
  const key = 'RESILIENCE_CIRCUITBREAKER_PERMITTEDCALLSINHALFOPENSTATE';
  const calls = process.env[key];
  return calls === undefined || calls === '' ? {} : { halfOpenSampling: { calls: positiveInteger(key, calls), threshold } };
}

function positiveInteger(key: string, value: string): number {
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed <= 0) {
    throw new Error(`${key} must be a positive integer, got: ${value}`);
  }
  return parsed;
}
