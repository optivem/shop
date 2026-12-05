import type { CountryConfig } from '../scenario-context.js';
import type { ThenContractStage } from '../then/then-contract.js';
import type { WhenStage } from '../when/when-stage.js';
import type { GivenStage } from './given-stage.js';
import type { GivenCountry as IGivenCountry } from '../../../port/given/steps/given-country.js';
import { assertNotAwaited } from '../assert-not-awaited.js';

export class GivenCountry implements IGivenCountry {
  constructor(
    private readonly stage: GivenStage,
    private readonly config: CountryConfig,
  ) {}

  withCode(country: string): this {
    this.config.country = country;
    this.config.literal = false;
    return this;
  }

  withLiteralCode(country: string): this {
    this.config.country = country;
    this.config.literal = true;
    return this;
  }

  withCountry(country: string): this {
    return this.withCode(country);
  }

  withTaxRate(taxRate: string | number): this {
    this.config.taxRate = typeof taxRate === 'number' ? taxRate.toString() : taxRate;
    return this;
  }

  and(): GivenStage {
    return this.stage;
  }

  when(): WhenStage {
    return this.stage.when();
  }

  then(): ThenContractStage;
  then(...args: unknown[]): ThenContractStage {
    assertNotAwaited(args);
    return this.stage.then();
  }
}
