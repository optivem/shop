export interface ThenErp extends PromiseLike<void> {
  /** Every ERP call fails: asking the ERP for its product list gets an error instead of the products. */
  isUnavailable(): this;
}
