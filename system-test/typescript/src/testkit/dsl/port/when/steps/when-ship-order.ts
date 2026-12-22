import type { ThenResultStage } from '../../then/then-result-stage.js';

export interface WhenShipOrder {
  withOrderNumber(orderNumber: string): this;
  /** The carrier is unavailable when the admin ships the order. */
  withCarrierUnavailable(): this;
  then(): ThenResultStage;
}
