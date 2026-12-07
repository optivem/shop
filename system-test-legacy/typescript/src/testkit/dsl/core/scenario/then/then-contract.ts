import { expect } from '@playwright/test';
import type { Result } from '../../../../common/result.js';
import type { GetTimeResponse } from '../../../../driver/port/external/clock/dtos/GetTimeResponse.js';
import type { GetProductResponse } from '../../../../driver/port/external/erp/dtos/GetProductResponse.js';
import type { GetProductsResponse } from '../../../../driver/port/external/erp/dtos/GetProductsResponse.js';
import type { ErpErrorResponse } from '../../../../driver/port/external/erp/dtos/errors/ErpErrorResponse.js';
import type { GetTaxResponse } from '../../../../driver/port/external/tax/dtos/GetTaxResponse.js';
import { GetProductImageVerification } from '../../usecase/external/erp/usecases/GetProductImageVerification.js';
import { GetProductVerification } from '../../usecase/external/erp/usecases/GetProductVerification.js';
import { GetProductsVerification } from '../../usecase/external/erp/usecases/GetProductsVerification.js';
import type { UseCaseContext } from '../../shared/use-case-context.js';
import type { AppContext } from '../app-context.js';
import type { ScenarioContext } from '../scenario-context.js';

import type { ThenStage as IThenStage } from '../../../port/then/then-stage.js';

export class ThenContractStage implements PromiseLike<void>, IThenStage {
  private readonly _clockAssertions: ((time: GetTimeResponse) => void)[] = [];
  private readonly _erpAssertions: ((products: Result<GetProductsResponse, ErpErrorResponse>) => void)[] = [];
  private readonly _productAssertions = new Map<string, ((product: GetProductResponse) => void | Promise<void>)[]>();
  private readonly _productListAssertions: ((products: GetProductsResponse) => void)[] = [];
  private readonly _countryAssertions = new Map<string, ((tax: GetTaxResponse) => void)[]>();
  private _executionPromise: Promise<void> | null = null;

  constructor(
    private readonly app: AppContext,
    private readonly ctx: ScenarioContext,
    readonly useCaseContext: UseCaseContext,
  ) {}

  clock(): ThenContractClock {
    return new ThenContractClock(this);
  }

  erp(): ThenContractErp {
    return new ThenContractErp(this);
  }

  product(sku: string): ThenContractProduct {
    return new ThenContractProduct(this, sku);
  }

  products(): ThenContractProducts {
    return new ThenContractProducts(this);
  }

  country(countryCode: string): ThenContractCountry {
    return new ThenContractCountry(this, countryCode);
  }

  _addClockAssertion(fn: (time: GetTimeResponse) => void): void {
    this._clockAssertions.push(fn);
  }

  _addErpAssertion(fn: (products: Result<GetProductsResponse, ErpErrorResponse>) => void): void {
    this._erpAssertions.push(fn);
  }

  _addProductAssertion(sku: string, fn: (product: GetProductResponse) => void | Promise<void>): void {
    const assertions = this._productAssertions.get(sku) ?? [];
    assertions.push(fn);
    this._productAssertions.set(sku, assertions);
  }

  _getProductImage(imageUrl: string) {
    return this.app.erpDriver.getProductImage({ imageUrl });
  }

  _addProductListAssertion(fn: (products: GetProductsResponse) => void): void {
    this._productListAssertions.push(fn);
  }

  _addCountryAssertion(country: string, fn: (tax: GetTaxResponse) => void): void {
    const assertions = this._countryAssertions.get(country) ?? [];
    assertions.push(fn);
    this._countryAssertions.set(country, assertions);
  }

  private async execute(): Promise<void> {
    if (this._executionPromise) return this._executionPromise;
    this._executionPromise = this._doExecute();
    return this._executionPromise;
  }

  private async _arrange(): Promise<void> {
    if (this.ctx.clockConfig) {
      await this.app.clockDriver.returnsTime({ time: this.ctx.clockConfig.time });
    }

    for (const pc of this.ctx.productConfigs) {
      const resolvedSku = this.useCaseContext.getParamValue(pc.sku);
      await this.app.erpDriver.returnsProduct({ ...pc, sku: resolvedSku });
    }

    for (const productList of this.ctx.productListConfigs) {
      const products = productList.map((pc) => ({ ...pc, sku: this.useCaseContext.getParamValue(pc.sku) }));
      const staged = await this.app.erpDriver.returnsProducts({ products });
      expect(staged.success).toBe(true);
    }

    if (this.ctx.erpUnavailable) {
      const outage = await this.app.erpDriver.returnsUnavailable();
      expect(outage.success).toBe(true);
    }

    for (const cc of this.ctx.countryConfigs) {
      const resolvedCountry = cc.literal ? cc.country : this.useCaseContext.getParamValueOrLiteral(cc.country);
      await this.app.taxDriver.returnsTaxRate({ country: resolvedCountry, taxRate: cc.taxRate });
    }
  }

  private async _runClockAssertions(): Promise<void> {
    if (this._clockAssertions.length === 0) return;
    const timeResult = await this.app.clockDriver.getTime();
    expect(timeResult.success).toBe(true);
    if (timeResult.success) {
      for (const fn of this._clockAssertions) fn(timeResult.value);
    }
  }

  private async _runErpAssertions(): Promise<void> {
    if (this._erpAssertions.length === 0) return;
    const productsResult = await this.app.erpDriver.getProducts();
    for (const fn of this._erpAssertions) fn(productsResult);
  }

  private async _runProductAssertions(): Promise<void> {
    for (const [sku, assertions] of this._productAssertions) {
      const resolvedSku = this.useCaseContext.getParamValue(sku);
      const productResult = await this.app.erpDriver.getProduct({ sku: resolvedSku });
      expect(productResult.success).toBe(true);
      if (productResult.success) {
        for (const fn of assertions) await fn(productResult.value);
      }
    }
  }

  private async _runProductListAssertions(): Promise<void> {
    if (this._productListAssertions.length === 0) return;
    const productsResult = await this.app.erpDriver.getProducts();
    expect(productsResult.success).toBe(true);
    if (productsResult.success) {
      for (const fn of this._productListAssertions) fn(productsResult.value);
    }
  }

  private async _runCountryAssertions(): Promise<void> {
    for (const [countryCode, assertions] of this._countryAssertions) {
      const resolvedCountry = this.useCaseContext.getParamValueOrLiteral(countryCode);
      const taxResult = await this.app.taxDriver.getTaxRate({ country: resolvedCountry });
      expect(taxResult.success).toBe(true);
      if (taxResult.success) {
        for (const fn of assertions) fn(taxResult.value);
      }
    }
  }

  private async _doExecute(): Promise<void> {
    await this._arrange();
    await this._runClockAssertions();
    await this._runErpAssertions();
    await this._runProductAssertions();
    await this._runProductListAssertions();
    await this._runCountryAssertions();
  }

  then<TResult1 = void, TResult2 = never>(
    onfulfilled?: ((value: void) => TResult1 | PromiseLike<TResult1>) | null,
    onrejected?: ((reason: unknown) => TResult2 | PromiseLike<TResult2>) | null,
  ): PromiseLike<TResult1 | TResult2> {
    return this.execute().then(onfulfilled, onrejected);
  }
}

export class ThenContractClock implements PromiseLike<void> {
  constructor(private readonly stage: ThenContractStage) {}

  hasTime(time?: string): this {
    this.stage._addClockAssertion((t) => {
      if (time) {
        expect(t.time).toContain(time);
      } else {
        expect(t.time).toBeTruthy();
      }
    });
    return this;
  }

  then<TResult1 = void, TResult2 = never>(
    onfulfilled?: ((value: void) => TResult1 | PromiseLike<TResult1>) | null,
    onrejected?: ((reason: unknown) => TResult2 | PromiseLike<TResult2>) | null,
  ): PromiseLike<TResult1 | TResult2> {
    return this.stage.then(onfulfilled, onrejected);
  }
}

export class ThenContractErp implements PromiseLike<void> {
  constructor(private readonly stage: ThenContractStage) {}

  isUnavailable(): this {
    this.stage._addErpAssertion((productsResult) => {
      expect(productsResult.success, 'Expected the ERP to be unavailable, but it listed its products').toBe(false);
    });
    return this;
  }

  then<TResult1 = void, TResult2 = never>(
    onfulfilled?: ((value: void) => TResult1 | PromiseLike<TResult1>) | null,
    onrejected?: ((reason: unknown) => TResult2 | PromiseLike<TResult2>) | null,
  ): PromiseLike<TResult1 | TResult2> {
    return this.stage.then(onfulfilled, onrejected);
  }
}

export class ThenContractProduct implements PromiseLike<void> {
  constructor(
    private readonly stage: ThenContractStage,
    private readonly sku: string,
  ) {}

  hasSku(expectedSku: string): this {
    this.stage._addProductAssertion(this.sku, (p) => {
      const resolved = this.stage.useCaseContext.getParamValue(expectedSku);
      expect(p.sku).toBe(resolved);
    });
    return this;
  }

  hasPrice(price: string): this {
    this.stage._addProductAssertion(this.sku, (p) => {
      new GetProductVerification(p, this.stage.useCaseContext).price(price);
    });
    return this;
  }

  hasAvailableQuantity(): this {
    this.stage._addProductAssertion(this.sku, (p) => {
      new GetProductVerification(p, this.stage.useCaseContext).hasAvailableQuantity();
    });
    return this;
  }

  hasTitle(title: string): this {
    this.stage._addProductAssertion(this.sku, (p) => {
      expect(p.title).toBe(title);
    });
    return this;
  }

  hasDescription(description: string): this {
    this.stage._addProductAssertion(this.sku, (p) => {
      expect(p.description).toBe(description);
    });
    return this;
  }

  hasCategory(category: string): this {
    this.stage._addProductAssertion(this.sku, (p) => {
      expect(p.category).toBe(category);
    });
    return this;
  }

  hasBrand(brand: string): this {
    this.stage._addProductAssertion(this.sku, (p) => {
      expect(p.brand).toBe(brand);
    });
    return this;
  }

  hasImageUrl(imageUrl: string): this {
    this.stage._addProductAssertion(this.sku, (p) => {
      new GetProductVerification(p, this.stage.useCaseContext).imageUrl(imageUrl);
    });
    return this;
  }

  hasImageOfType(contentType: string): this {
    this.stage._addProductAssertion(this.sku, async (p) => {
      new GetProductVerification(p, this.stage.useCaseContext).hasImageUrl();
      const imageUrl = p.imageUrl ?? '';
      const imageResult = await this.stage._getProductImage(imageUrl);
      expect(imageResult.success, `Expected the image at '${imageUrl}' to be served`).toBe(true);
      if (imageResult.success) {
        new GetProductImageVerification(imageResult.value, this.stage.useCaseContext).contentType(contentType).notEmpty();
      }
    });
    return this;
  }

  then<TResult1 = void, TResult2 = never>(
    onfulfilled?: ((value: void) => TResult1 | PromiseLike<TResult1>) | null,
    onrejected?: ((reason: unknown) => TResult2 | PromiseLike<TResult2>) | null,
  ): PromiseLike<TResult1 | TResult2> {
    return this.stage.then(onfulfilled, onrejected);
  }
}

export class ThenContractProducts implements PromiseLike<void> {
  constructor(private readonly stage: ThenContractStage) {}

  /** Finds the SKU in the ERP product list and checks its price; the list's size is not asserted (the real ERP lists other products too). */
  containsProduct(skuAlias: string, price: string): this {
    this.stage._addProductListAssertion((response) => {
      new GetProductsVerification(response, this.stage.useCaseContext).containsProduct(skuAlias, price);
    });
    return this;
  }

  then<TResult1 = void, TResult2 = never>(
    onfulfilled?: ((value: void) => TResult1 | PromiseLike<TResult1>) | null,
    onrejected?: ((reason: unknown) => TResult2 | PromiseLike<TResult2>) | null,
  ): PromiseLike<TResult1 | TResult2> {
    return this.stage.then(onfulfilled, onrejected);
  }
}

export class ThenContractCountry implements PromiseLike<void> {
  constructor(
    private readonly stage: ThenContractStage,
    private readonly countryCode: string,
  ) {}

  hasCountry(expected: string): this {
    this.stage._addCountryAssertion(this.countryCode, (t) => {
      const resolved = this.stage.useCaseContext.getParamValueOrLiteral(expected);
      expect(t.country).toBe(resolved);
    });
    return this;
  }

  hasTaxRate(rate: string): this {
    this.stage._addCountryAssertion(this.countryCode, (t) => {
      expect(t.taxRate).toBe(Number(rate));
    });
    return this;
  }

  hasTaxRateIsPositive(): this {
    this.stage._addCountryAssertion(this.countryCode, (t) => {
      expect(t.taxRate).toBeGreaterThan(0);
    });
    return this;
  }

  then<TResult1 = void, TResult2 = never>(
    onfulfilled?: ((value: void) => TResult1 | PromiseLike<TResult1>) | null,
    onrejected?: ((reason: unknown) => TResult2 | PromiseLike<TResult2>) | null,
  ): PromiseLike<TResult1 | TResult2> {
    return this.stage.then(onfulfilled, onrejected);
  }
}
