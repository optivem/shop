import type { ThenResultStage } from '../../then/then-result-stage.js';

export interface WhenCarrierReportsDelivery {
  withOrderNumber(orderNumber: string): this;
  then(): ThenResultStage;
}
