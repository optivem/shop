import type { ScenarioContext } from '../scenario-context.js';
import type { ThenContractStage } from '../then/then-contract.js';
import type { WhenStage } from '../when/when-stage.js';
import type { GivenStage } from './given-stage.js';
import type { GivenPayment as IGivenPayment } from '../../../port/given/steps/given-payment.js';
import { assertNotAwaited } from '../assert-not-awaited.js';

/**
 * The Payment provider's answer to every payment of the scenario: approved with a reference, declined, or
 * unavailable. It is staged after the other givens, so orders placed as givens are still paid.
 */
export class GivenPayment implements IGivenPayment {
  constructor(
    private readonly stage: GivenStage,
    private readonly ctx: ScenarioContext,
  ) {}

  approves(paymentReference: string): this {
    this.ctx.paymentConfig = { outcome: 'approved', paymentReference };
    return this;
  }

  declines(): this {
    this.ctx.paymentConfig = { outcome: 'declined' };
    return this;
  }

  unavailable(): this {
    this.ctx.paymentConfig = { outcome: 'unavailable' };
    return this;
  }

  and(): GivenStage {
    return this.stage;
  }

  when(): WhenStage {
    return this.stage.when();
  }

  then(): ThenContractStage;
  then(...args: unknown[]): ThenContractStage {
    assertNotAwaited(args);
    return this.stage.then();
  }
}
