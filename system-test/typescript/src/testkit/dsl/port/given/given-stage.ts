import type { GivenClock } from './steps/given-clock.js';
import type { GivenErp } from './steps/given-erp.js';
import type { GivenPayment } from './steps/given-payment.js';
import type { GivenProduct } from './steps/given-product.js';
import type { GivenProducts } from './steps/given-products.js';
import type { GivenPromotion } from './steps/given-promotion.js';
import type { GivenCoupon } from './steps/given-coupon.js';
import type { GivenCountry } from './steps/given-country.js';
import type { GivenOrder } from './steps/given-order.js';
import type { GivenProfile } from './steps/given-profile.js';
import type { GivenNewCustomer } from './steps/given-new-customer.js';
import type { WhenStage } from '../when/when-stage.js';
import type { ThenStage } from '../then/then-stage.js';

export interface GivenStage {
  clock(): GivenClock;
  erp(): GivenErp;
  /** The Payment provider's answer to every payment of the scenario. */
  payment(): GivenPayment;
  product(): GivenProduct;
  /** Stages the ERP product list; it replaces the default product, so a list scenario sees only what it stages. */
  products(): GivenProducts;
  promotion(): GivenPromotion;
  coupon(): GivenCoupon;
  country(): GivenCountry;
  order(): GivenOrder;
  profile(): GivenProfile;
  /** The scenario's customer is a new one: a sign-in account of its own, with no saved profile and no orders. */
  newCustomer(): GivenNewCustomer;
  /**
   * Logs in as the customer known in this scenario by the given alias, or as the default customer (customer1, or
   * the new customer when the scenario has one) when no alias is given.
   */
  loggedInAsCustomer(alias?: string): GivenStage;
  loggedInAsAdmin(): GivenStage;
  notLoggedIn(): GivenStage;
  and(): GivenStage;
  when(): WhenStage;
  then(): ThenStage;
}
