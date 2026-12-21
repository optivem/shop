/**
 * The payment provider could not answer: it is unreachable, timed out,
 * returned an error status or a malformed response. A declined payment is not
 * this; it is an answer.
 */
export class PaymentUnavailableException extends Error {
  constructor(message: string, options?: ErrorOptions) {
    super(message, options);
    this.name = 'PaymentUnavailableException';
  }
}
