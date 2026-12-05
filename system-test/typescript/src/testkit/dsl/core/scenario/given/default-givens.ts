import { DEFAULTS } from '../defaults.js';
import type { ClockConfig, CountryConfig, CouponConfig, ProductConfig, ProfileConfig, ScenarioContext } from '../scenario-context.js';

/** Single owner of which default givens a scenario gets; values come only from DEFAULTS. */
export const DefaultGivens = {
  product(): ProductConfig {
    return { sku: DEFAULTS.SKU, price: DEFAULTS.UNIT_PRICE };
  },

  country(): CountryConfig {
    return { country: DEFAULTS.COUNTRY, taxRate: DEFAULTS.TAX_RATE };
  },

  profile(): ProfileConfig {
    return {
      firstName: DEFAULTS.FIRST_NAME,
      lastName: DEFAULTS.LAST_NAME,
      street: DEFAULTS.STREET,
      postalCode: DEFAULTS.POSTAL_CODE,
      city: DEFAULTS.CITY,
      country: DEFAULTS.PROFILE_COUNTRY,
    };
  },

  coupon(): CouponConfig {
    return { code: DEFAULTS.COUPON_CODE, discountRate: Number(DEFAULTS.DISCOUNT_RATE) };
  },

  clock(): ClockConfig {
    return { time: DEFAULTS.NOW };
  },

  /**
   * The clock to set up: the declared one, else the default. The system reads "now" from it when it places or
   * cancels an order or publishes a coupon, and the clock stub has no time of its own.
   */
  clockFor(ctx: ScenarioContext): ClockConfig {
    return ctx.clockConfig ?? DefaultGivens.clock();
  },

  /** The products to set up: those declared, else the default one. */
  productsFor(ctx: ScenarioContext): ProductConfig[] {
    return ctx.hasExplicitProduct ? ctx.productConfigs : [DefaultGivens.product()];
  },

  /** The countries to set up: those declared, else the default one. */
  countriesFor(ctx: ScenarioContext): CountryConfig[] {
    return ctx.countryConfigs.length > 0 ? ctx.countryConfigs : [DefaultGivens.country()];
  },

  /** The coupons to publish: those declared, else the default one when orders exist. */
  couponsFor(ctx: ScenarioContext): CouponConfig[] {
    if (ctx.couponConfigs.length > 0 || ctx.orderConfigs.length === 0) return ctx.couponConfigs;
    return [DefaultGivens.coupon()];
  },
};
