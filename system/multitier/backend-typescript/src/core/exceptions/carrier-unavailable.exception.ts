/** What the carrier was asked for. */
export type CarrierOperation = 'shipping' | 'tracking';

/**
 * The carrier could not answer: it is unreachable, timed out, or returned an
 * error status or an answer that cannot be used. The operation says what it
 * was asked for, which decides what the client is told.
 */
export class CarrierUnavailableException extends Error {
  constructor(
    readonly operation: CarrierOperation,
    message: string,
    options?: ErrorOptions,
  ) {
    super(message, options);
    this.name = 'CarrierUnavailableException';
  }
}
