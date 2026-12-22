import { Injectable, Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { TaskCancelledError } from 'cockatiel';
import {
  CarrierCreateShipmentResponse,
  CarrierGetShipmentResponse,
} from '../../dtos/external/carrier-shipment-response.dto';
import { CarrierUnavailableException } from '../../exceptions/carrier-unavailable.exception';
import {
  HttpStatusError,
  errorMessage,
  fetchJson,
  postJson,
} from './fetch-json';
import {
  type IdempotentCallPolicy,
  idempotentCallPolicy,
  nonIdempotentCallPolicy,
  resilienceOptionsFrom,
} from './resilience';

/** Ships orders through the carrier and reads back their shipments. */
@Injectable()
export class CarrierGateway {
  private readonly logger = new Logger(CarrierGateway.name);
  private readonly carrierUrl: string;
  // Creating and cancelling a shipment are POSTs, so the policy never retries them; reading one is
  // a GET and is. createShipment itself repeats a create that timed out, with the same key.
  private readonly postPolicy: IdempotentCallPolicy;
  private readonly readPolicy: IdempotentCallPolicy;

  constructor(private readonly configService: ConfigService) {
    this.carrierUrl = this.configService.get<string>(
      'CARRIER_API_URL',
      'http://localhost:9001/carrier',
    );
    const options = resilienceOptionsFrom(this.configService);
    this.postPolicy = nonIdempotentCallPolicy(options);
    this.readPolicy = idempotentCallPolicy(options);
  }

  /**
   * Asks the carrier to ship the order and returns the shipment, which always
   * has a tracking number. The order number is the Idempotency-Key, so asking
   * again for the same order answers with the same shipment. A request that
   * times out is therefore repeated once, to learn the tracking number. No
   * usable answer (unreachable, timed out twice, any status but 201, a body
   * that cannot be read or names no usable tracking number, an open breaker)
   * is a CarrierUnavailableException.
   */
  async createShipment(
    orderNumber: string,
  ): Promise<CarrierCreateShipmentResponse> {
    const url = `${this.carrierUrl}/api/shipments`;
    const create = () =>
      this.postPolicy((signal) =>
        postJson(
          url,
          { orderNumber },
          CarrierCreateShipmentResponse,
          signal,
          201,
          { 'Idempotency-Key': orderNumber },
        ),
      );
    try {
      try {
        return await create();
      } catch (e) {
        if (!isTimeout(e)) {
          throw e;
        }
        this.logger.warn(
          `Creating the shipment for order ${orderNumber} timed out, asking the carrier once more. ${errorMessage(e)}`,
        );
        return await create();
      }
    } catch (e) {
      throw new CarrierUnavailableException(
        'shipping',
        `Failed to create a shipment at URL: ${url}. ${errorMessage(e)}`,
        { cause: e },
      );
    }
  }

  /**
   * Cancels a shipment at the carrier. Only the status of the answer is read:
   * anything but 200 throws.
   */
  async cancelShipment(trackingNumber: string): Promise<void> {
    const url = `${this.carrierUrl}/api/shipments/${encodeURIComponent(trackingNumber)}/cancel`;
    await this.postPolicy(async (signal) => {
      const response = await fetch(url, { method: 'POST', signal });
      if (response.status !== 200) {
        throw new HttpStatusError(url, response.status, await response.text());
      }
    });
  }

  /**
   * The shipment as the carrier reports it now, always with a status. No
   * usable answer (unreachable, an error status, a tracking number it does not
   * know, a body that cannot be read, an open breaker) is a
   * CarrierUnavailableException.
   */
  async getShipment(
    trackingNumber: string,
  ): Promise<CarrierGetShipmentResponse> {
    const url = `${this.carrierUrl}/api/shipments/${encodeURIComponent(trackingNumber)}`;
    try {
      return await this.readPolicy((signal) =>
        fetchJson(url, CarrierGetShipmentResponse, signal),
      );
    } catch (e) {
      throw new CarrierUnavailableException(
        'tracking',
        `Failed to fetch a shipment from URL: ${url}. ${errorMessage(e)}`,
        { cause: e },
      );
    }
  }
}

function isTimeout(error: unknown): boolean {
  return (
    error instanceof TaskCancelledError ||
    (error instanceof Error &&
      (error.name === 'AbortError' || error.name === 'TimeoutError'))
  );
}
