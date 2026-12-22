import type { ThenResultStage } from '../../then/then-result-stage.js';

export interface WhenShipOrder {
  withOrderNumber(orderNumber: string): this;
  then(): ThenResultStage;
}
