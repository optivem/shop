import type { ProductConfig } from '../scenario-context.js';
import type { ThenContractStage } from '../then/then-contract.js';
import type { WhenStage } from '../when/when-stage.js';
import type { GivenStage } from './given-stage.js';
import type { GivenProduct as IGivenProduct } from '../../../port/given/steps/given-product.js';
import { assertNotAwaited } from '../assert-not-awaited.js';

export class GivenProduct implements IGivenProduct {
  constructor(
    private readonly stage: GivenStage,
    private readonly config: ProductConfig,
  ) {}

  withSku(sku: string): this {
    this.config.sku = sku;
    return this;
  }

  withUnitPrice(price: string): this {
    this.config.price = price;
    return this;
  }

  withTitle(title: string): this {
    this.config.title = title;
    return this;
  }

  withDescription(description: string): this {
    this.config.description = description;
    return this;
  }

  withCategory(category: string): this {
    this.config.category = category;
    return this;
  }

  withBrand(brand: string): this {
    this.config.brand = brand;
    return this;
  }

  withImageUrl(imageUrl: string): this {
    this.config.imageUrl = imageUrl;
    return this;
  }

  withAvailableQuantity(availableQuantity: number): this {
    this.config.availableQuantity = availableQuantity;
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
