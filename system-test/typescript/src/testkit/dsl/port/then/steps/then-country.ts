export interface ThenCountry extends PromiseLike<void> {
  hasCountry(country: string): this;
  hasTaxRate(taxRate: string): this;
  hasTaxRateIsPositive(): this;
}
