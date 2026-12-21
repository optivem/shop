/**
 * Part of the driver port contract: every driver port extends it, because a driver holds a
 * resource (a browser, an HTTP client, a connection) that must be released after each test.
 * It lives in driver/port/shared, not in the DSL, so the driver layer never depends on the layer that uses it.
 */
export interface AsyncCloseable {
  close(): Promise<void>;
}
