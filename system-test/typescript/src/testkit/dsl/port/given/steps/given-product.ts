import type { GivenStage } from '../given-stage.js';
import type { WhenStage } from '../../when/when-stage.js';
import type { ThenStage } from '../../then/then-stage.js';

export interface GivenProduct {
  withSku(sku: string): GivenProduct;
  withUnitPrice(unitPrice: string): GivenProduct;
  withTitle(title: string): GivenProduct;
  withDescription(description: string): GivenProduct;
  withCategory(category: string): GivenProduct;
  withBrand(brand: string): GivenProduct;
  withImageUrl(imageUrl: string): GivenProduct;
  /** The units the ERP reports in stock (stub only: the real ERP's stock is read-only). */
  withAvailableQuantity(availableQuantity: number): GivenProduct;
  and(): GivenStage;
  when(): WhenStage;
  then(): ThenStage;
}
