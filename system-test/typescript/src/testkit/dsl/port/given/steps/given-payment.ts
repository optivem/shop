import type { GivenStage } from '../given-stage.js';
import type { WhenStage } from '../../when/when-stage.js';
import type { ThenStage } from '../../then/then-stage.js';

export interface GivenPayment {
  /** The Payment provider approves the payment, with this payment reference. */
  approves(paymentReference: string): GivenPayment;
  /** The Payment provider declines the payment. */
  declines(): GivenPayment;
  /** The Payment provider can't be reached. */
  unavailable(): GivenPayment;
  and(): GivenStage;
  when(): WhenStage;
  then(): ThenStage;
}
