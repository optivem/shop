import { Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { PaymentPayResponse } from '../../dtos/external/payment-pay-response.dto';
import { PaymentUnavailableException } from '../../exceptions/payment-unavailable.exception';
import { errorMessage, postJson } from './fetch-json';
import {
  type IdempotentCallPolicy,
  nonIdempotentCallPolicy,
  resilienceOptionsFrom,
} from './resilience';

@Injectable()
export class PaymentGateway {
  private readonly paymentUrl: string;
  // Its own circuit breaker; a payment is a POST, so it is never retried.
  private readonly policy: IdempotentCallPolicy;

  constructor(private readonly configService: ConfigService) {
    this.paymentUrl = this.configService.get<string>(
      'PAYMENT_API_URL',
      'http://localhost:9001/payment',
    );
    this.policy = nonIdempotentCallPolicy(
      resilienceOptionsFrom(this.configService),
    );
  }

  /**
   * Asks the payment provider to take `amount`. Approved and declined are
   * both answers and are returned; no answer (unreachable, an error status, a
   * body that cannot be read, an open breaker) is a
   * PaymentUnavailableException. The token is passed on unchanged and never
   * logged.
   */
  async pay(amount: number, paymentToken: string): Promise<PaymentPayResponse> {
    const url = `${this.paymentUrl}/api/payments`;
    try {
      return await this.policy((signal) =>
        postJson(url, { amount, paymentToken }, PaymentPayResponse, signal),
      );
    } catch (e) {
      throw new PaymentUnavailableException(
        `Failed to take a payment at URL: ${url}. ${errorMessage(e)}`,
        { cause: e },
      );
    }
  }
}
