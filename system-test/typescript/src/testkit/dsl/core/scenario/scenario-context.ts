// Together with `app-context.ts`, this file holds the scenario state,
// split deliberately:
// `scenario-context.ts` holds Given-stage scenario data (products, coupons, orders, etc.),
// and `app-context.ts` holds the active channel and driver registry.

import type { OrderStatus } from '../../../common/domain/OrderStatus.js';
import { UserIdentity } from '../../../driver/port/shared/user-identity.js';
import { DEFAULTS } from './defaults.js';
import { CustomerAliases } from './given/customer-aliases.js';

export interface ClockConfig {
  time: string;
}

export interface ProductConfig {
  sku: string;
  price: string;
  /** Unset → the ERP driver's default. */
  title?: string;
  description?: string;
  category?: string;
  brand?: string;
  imageUrl?: string;
  /** Units the ERP reports in stock (stub only). */
  availableQuantity?: number;
}

export interface PromotionConfig {
  promotionActive: boolean;
  discount: string;
}

export interface CouponConfig {
  code: string;
  discountRate: string;
  validFrom?: string;
  validTo?: string;
  usageLimit?: string;
}

export interface CountryConfig {
  country: string;
  taxRate: string;
  /** The code is used as it is, never resolved as an alias (checkout's and the profile's US, DE or GB). */
  literal?: boolean;
}

export interface OrderConfig {
  sku: string;
  quantity: string;
  country: string;
  couponCode: string | null;
  /** Alias of the Idempotency-Key the order is placed with; undefined means no key. */
  idempotencyKey?: string;
  status: OrderStatus;
  orderNumber?: string;
  /** Alias of the customer who places the order; undefined means the default customer. */
  placedByAlias?: string;
  /** When the order is placed (ISO-8601): the clock is set to it just before; undefined leaves the clock as it is. */
  placedAt?: string;
}

/** A shipping address as the scenario states it; its country is an alias, resolved like an order's country. */
export interface ShippingAddressConfig {
  firstName: string;
  lastName: string;
  street: string;
  postalCode: string;
  city: string;
  country: string;
}

export interface ProfileConfig {
  firstName: string;
  lastName: string;
  street: string;
  postalCode: string;
  city: string;
  country: string;
  /** Alias of the customer who saves the profile; undefined means the default customer. */
  savedByAlias?: string;
}

export interface NewCustomerConfig {
  firstName: string;
  lastName: string;
  /** Undefined means a unique address. */
  email?: string;
  /** The shipping country chosen on the sign-up form; only used when signedUp is set. */
  country: string;
  /** Set when the visitor creates the account through the shop's sign-up (UC-013) instead of the admin API. */
  signedUp?: boolean;
}

/** The Payment provider's answer to every payment of the scenario. */
export interface PaymentConfig {
  outcome: 'approved' | 'declined' | 'unavailable';
  /** The reference an approved payment returns; only used when approved. */
  paymentReference?: string;
}

export class ScenarioContext {
  clockConfig: ClockConfig | null = null;
  productConfigs: ProductConfig[] = [];
  /** Each given().products() call stages one ERP product list. */
  productListConfigs: ProductConfig[][] = [];
  couponConfigs: CouponConfig[] = [];
  countryConfigs: CountryConfig[] = [];
  orderConfigs: OrderConfig[] = [];
  profileConfigs: ProfileConfig[] = [];
  /** Set when the scenario's customer is a new one, created when the scenario is set up. */
  newCustomerConfig: NewCustomerConfig | null = null;
  hasExplicitProduct = false;
  promotionConfig: PromotionConfig = { promotionActive: DEFAULTS.PROMOTION_ACTIVE, discount: DEFAULTS.PROMOTION_DISCOUNT };
  hasExplicitPromotion = false;
  /** When set, every ERP call fails, whatever products or promotion are staged. */
  erpUnavailable = false;
  /** When set, every ERP call answers only after the system's outbound timeout, whatever is staged. */
  erpSlow = false;
  /** When set, the Payment provider is staged to answer every payment this way, after the given orders are placed. */
  paymentConfig: PaymentConfig | null = null;
  readonly customers = new CustomerAliases();
  private loggedIn: () => UserIdentity | Promise<UserIdentity> = () => UserIdentity.DEFAULT;
  private loggedInChosen = false;

  constructor(private readonly onExecuted?: () => void) {}

  /** Chooses who the scenario's action is performed as; resolved lazily so aliases are assigned in order of first use. */
  logInAs(identity: () => UserIdentity | Promise<UserIdentity>): void {
    this.loggedIn = identity;
    this.loggedInChosen = true;
  }

  /** Operations with no explicit customer run as the default customer, so customer1 must stay theirs. */
  reserveDefaultCustomerIfUsed(): void {
    if (
      !this.loggedInChosen ||
      this.orderConfigs.some((order) => order.placedByAlias === undefined) ||
      this.profileConfigs.some((profile) => profile.savedByAlias === undefined)
    ) {
      this.customers.reserveDefaultCustomer();
    }
  }

  /** The identity the scenario's action runs as. */
  async loggedInIdentity(): Promise<UserIdentity> {
    return this.loggedIn();
  }

  /** The identity that places the given order. */
  placingIdentity(order: OrderConfig): UserIdentity {
    return order.placedByAlias === undefined ? this.customers.defaultCustomer() : this.customers.resolve(order.placedByAlias);
  }

  /** The identity that saves the given profile. */
  savingIdentity(profile: ProfileConfig): UserIdentity {
    return profile.savedByAlias === undefined ? this.customers.defaultCustomer() : this.customers.resolve(profile.savedByAlias);
  }

  /** Signals that the scenario's action has been initiated (called from each When-step's `then()`). */
  markExecuted(): void {
    this.onExecuted?.();
  }
}
