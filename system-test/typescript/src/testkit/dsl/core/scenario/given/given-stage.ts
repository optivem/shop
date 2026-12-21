import { DEFAULTS } from '../defaults.js';
import type { UseCaseContext } from '../../shared/use-case-context.js';
import type { AppContext } from '../app-context.js';
import type { ScenarioContext, ProductConfig, CouponConfig, CountryConfig, OrderConfig, ProfileConfig } from '../scenario-context.js';
import { WhenStage } from '../when/when-stage.js';
import { ThenContractStage } from '../then/then-contract.js';
import { DefaultGivens } from './default-givens.js';
import { GivenClock } from './given-clock.js';
import { GivenErp } from './given-erp.js';
import { GivenPayment } from './given-payment.js';
import { GivenProduct } from './given-product.js';
import { GivenProducts } from './given-products.js';
import { GivenPromotion } from './given-promotion.js';
import { GivenCoupon } from './given-coupon.js';
import { GivenCountry } from './given-country.js';
import { GivenOrder } from './given-order.js';
import { GivenProfile } from './given-profile.js';
import { GivenNewCustomer } from './given-new-customer.js';
import type { GivenStage as IGivenStage } from '../../../port/given/given-stage.js';
import { UserIdentity } from '../../../../driver/port/shared/user-identity.js';
import { assertNotAwaited } from '../assert-not-awaited.js';

export class GivenStage implements IGivenStage {
  constructor(
    private readonly app: AppContext,
    private readonly ctx: ScenarioContext,
    private readonly useCaseContext: UseCaseContext,
  ) {}

  clock(): GivenClock {
    this.ctx.clockConfig = { time: DEFAULTS.CLOCK_TIME };
    return new GivenClock(this, this.ctx.clockConfig);
  }

  erp(): GivenErp {
    return new GivenErp(this, this.ctx);
  }

  payment(): GivenPayment {
    return new GivenPayment(this, this.ctx);
  }

  product(): GivenProduct {
    const config: ProductConfig = DefaultGivens.product();
    this.ctx.productConfigs.push(config);
    this.ctx.hasExplicitProduct = true;
    return new GivenProduct(this, config);
  }

  /** Stages the ERP product list; it replaces the default product, so a list scenario sees only what it stages. */
  products(): GivenProducts {
    const products: ProductConfig[] = [];
    this.ctx.productListConfigs.push(products);
    this.ctx.hasExplicitProduct = true;
    return new GivenProducts(this, products);
  }

  promotion(): GivenPromotion {
    this.ctx.hasExplicitPromotion = true;
    return new GivenPromotion(this, this.ctx.promotionConfig);
  }

  coupon(): GivenCoupon {
    const config: CouponConfig = DefaultGivens.coupon();
    this.ctx.couponConfigs.push(config);
    return new GivenCoupon(this, config);
  }

  country(): GivenCountry {
    const config: CountryConfig = DefaultGivens.country();
    this.ctx.countryConfigs.push(config);
    return new GivenCountry(this, config);
  }

  order(): GivenOrder {
    const config: OrderConfig = {
      sku: DEFAULTS.SKU,
      quantity: DEFAULTS.QUANTITY,
      country: DEFAULTS.COUNTRY,
      couponCode: null,
      status: DEFAULTS.ORDER_STATUS,
    };
    this.ctx.orderConfigs.push(config);
    return new GivenOrder(this, config, this.ctx.customers);
  }

  profile(): GivenProfile {
    const config: ProfileConfig = DefaultGivens.profile();
    this.ctx.profileConfigs.push(config);
    return new GivenProfile(this, config, this.ctx.customers);
  }

  /** The scenario's customer is a new one: a sign-in account of its own, with no saved profile and no orders. */
  newCustomer(): GivenNewCustomer {
    this.ctx.newCustomerConfig ??= {
      firstName: DEFAULTS.FIRST_NAME,
      lastName: DEFAULTS.LAST_NAME,
      country: DEFAULTS.SIGN_UP_COUNTRY,
    };
    this.ctx.customers.useNewDefaultCustomer();
    return new GivenNewCustomer(this, this.ctx.newCustomerConfig);
  }

  /**
   * Logs in as the customer known in this scenario by the given alias, or as the default customer (customer1, or
   * the new customer when the scenario has one) when no alias is given.
   */
  loggedInAsCustomer(alias?: string): this {
    const customers = this.ctx.customers;
    if (alias === undefined) {
      customers.reserveDefaultCustomer();
      this.ctx.logInAs(() => customers.defaultCustomer());
    } else {
      customers.register(alias);
      this.ctx.logInAs(() => customers.resolve(alias));
    }
    return this;
  }

  loggedInAsAdmin(): this {
    this.ctx.logInAs(() => this.app.scenarioAdmin());
    return this;
  }

  notLoggedIn(): this {
    this.ctx.logInAs(() => UserIdentity.ANONYMOUS);
    return this;
  }

  and(): this {
    return this;
  }

  when(): WhenStage {
    return new WhenStage(this.app, this.ctx, this.useCaseContext);
  }

  then(): ThenContractStage;
  then(...args: unknown[]): ThenContractStage {
    assertNotAwaited(args);
    return new ThenContractStage(this.app, this.ctx, this.useCaseContext);
  }
}
