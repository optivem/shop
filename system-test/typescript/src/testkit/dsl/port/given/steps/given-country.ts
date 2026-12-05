import type { GivenStage } from '../given-stage.js';
import type { WhenStage } from '../../when/when-stage.js';
import type { ThenStage } from '../../then/then-stage.js';

export interface GivenCountry {
  withCode(country: string): GivenCountry;
  /**
   * A country code the system offers as it is (checkout's and the profile's US, DE or GB), staged without an
   * alias. Every scenario that stages the same code shares its stub, so only one test at a time may use it.
   */
  withLiteralCode(country: string): GivenCountry;
  withTaxRate(taxRate: string | number): GivenCountry;
  and(): GivenStage;
  when(): WhenStage;
  then(): ThenStage;
}
