import type { AsyncCloseable } from '../shared/async-closeable.js';
import type { OrderPlacedEvent } from './order-placed-event.js';

/** Reads the OrderPlaced events shop publishes, to check them asynchronously. */
export interface OrderPlacedEventsDriver extends AsyncCloseable {
  /** The OrderPlaced event of this order, once it is published within the timeout; undefined when it never is. */
  awaitOrderPlaced(orderNumber: string, timeoutMs: number): Promise<OrderPlacedEvent | undefined>;
}
