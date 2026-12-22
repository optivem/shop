import type { OrderStatus } from '../../../../common/domain/OrderStatus.js';
export interface ThenOrder extends PromiseLike<void> {
  and(): this;
  hasSku(expectedSku: string): this;
  hasQuantity(expectedQuantity: number): this;
  hasUnitPrice(expectedUnitPrice: string): this;
  hasBasePrice(basePrice: string): this;
  hasSubtotalPrice(subtotalPrice: string): this;
  hasTotalPrice(totalPrice: string): this;
  hasStatus(expectedStatus: OrderStatus): this;
  hasTotalPriceGreaterThanZero(): this;
  hasOrderNumberPrefix(expectedPrefix: string): this;
  /** The order is the one known in this scenario by the given order-number alias. */
  hasOrderNumber(orderNumber: string): this;
  /** The order is not the one known in this scenario by the given order-number alias. */
  doesNotHaveOrderNumber(orderNumber: string): this;
  /** The order shows the tracking number the carrier gave its shipment (API only). */
  hasTrackingNumberFromCarrier(): this;
  hasDiscountRate(expectedDiscountRate: string): this;
  hasDiscountAmount(expectedDiscountAmount: string): this;
  hasAppliedCoupon(expectedCouponCode?: string | null): this;
  hasTaxRate(expectedTaxRate: string): this;
  hasTaxAmount(expectedTaxAmount: string): this;
  hasCountry(expectedCountry: string): this;
  hasShippingAddress(firstName: string, lastName: string, street: string, postalCode: string, city: string, country: string): this;
  hasNoShippingAddress(): this;
  /** The country as a code, such as "DE", not an alias: checkout offers only real shipping countries. */
  hasCountryCode(expectedCountry: string): this;
  /** The shipping address, with its country as a code, not an alias. */
  hasShippingAddressWithCountryCode(firstName: string, lastName: string, street: string, postalCode: string, city: string, country: string): this;
}
