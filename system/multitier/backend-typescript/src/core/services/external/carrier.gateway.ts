import { Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import {
  CarrierCreateShipmentResponse,
  CarrierGetShipmentResponse,
} from '../../dtos/external/carrier-shipment-response.dto';
import { CarrierUnavailableException } from '../../exceptions/carrier-unavailable.exception';
import { errorMessage, fetchJson, postJson } from './fetch-json';
import {
  type IdempotentCallPolicy,
  idempotentCallPolicy,
  nonIdempotentCallPolicy,
  resilienceOptionsFrom,
} from './resilience';

/** Ships orders through the carrier and reads back their shipments. */
@Injectable()
export class CarrierGateway {
  private readonly carrierUrl: string;
  // Creating a shipment is a POST, so it is never retried (a retry could ship the order twice);
  // reading one is a GET and is.
  private readonly createPolicy: IdempotentCallPolicy;
  private readonly readPolicy: IdempotentCallPolicy;

  constructor(private readonly configService: ConfigService) {
    this.carrierUrl = this.configService.get<string>(
      'CARRIER_API_URL',
      'http://localhost:9001/carrier',
    );
    const options = resilienceOptionsFrom(this.configService);
    this.createPolicy = nonIdempotentCallPolicy(options);
    this.readPolicy = idempotentCallPolicy(options);
  }

  /**
   * Asks the carrier to ship the order and returns the new shipment, which
   * always has a tracking number. No usable answer (unreachable, any status
   * but 201, a body that cannot be read or names no usable tracking number, an
   * open breaker) is a CarrierUnavailableException.
   */
  async createShipment(
    orderNumber: string,
  ): Promise<CarrierCreateShipmentResponse> {
    const url = `${this.carrierUrl}/api/shipments`;
    try {
      return await this.createPolicy((signal) =>
        postJson(
          url,
          { orderNumber },
          CarrierCreateShipmentResponse,
          signal,
          201,
        ),
      );
    } catch (e) {
      throw new CarrierUnavailableException(
        'shipping',
        `Failed to create a shipment at URL: ${url}. ${errorMessage(e)}`,
        { cause: e },
      );
    }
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
