import { DEFAULTS } from '../defaults.js';
import type { UseCaseContext } from '../../shared/use-case-context.js';
import type { AppContext } from '../app-context.js';
import type { ScenarioContext } from '../scenario-context.js';
import { stageShipment } from '../carrier-shipments.js';
import { ThenShipmentResultStage } from '../then/then-shipment.js';
import { assertNotAwaited } from '../assert-not-awaited.js';

export class WhenShipOrder {
  private orderNumber: string = DEFAULTS.ORDER_NUMBER;

  constructor(
    private readonly app: AppContext,
    private readonly ctx: ScenarioContext,
    private readonly useCaseContext: UseCaseContext,
  ) {}

  withOrderNumber(orderNumber: string): this {
    this.orderNumber = orderNumber;
    return this;
  }

  then(): ThenShipmentResultStage;
  then(...args: unknown[]): ThenShipmentResultStage {
    assertNotAwaited(args);
    this.ctx.markExecuted();
    return new ThenShipmentResultStage(this.app, this.ctx, this.useCaseContext, this.orderNumber, async (orderNumber) => {
      await stageShipment(this.app, this.useCaseContext, orderNumber);
      return this.app.myShop('dynamic').shipOrder({ orderNumber });
    });
  }
}
