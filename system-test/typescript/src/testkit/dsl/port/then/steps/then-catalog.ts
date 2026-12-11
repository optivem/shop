export interface ThenCatalogResultStage {
  shouldSucceed(): ThenCatalogSuccess;
  shouldFail(): ThenCatalogFailure;
}

export interface ThenCatalogSuccess extends PromiseLike<void> {
  and(): this;
  /** The catalog the executed browse showed. */
  catalog(): ThenCatalog;
}

export interface ThenCatalogFailure extends PromiseLike<void> {
  and(): this;
  errorMessage(expectedMessage: string): this;
}

/** The catalog the executed browse showed. SKUs are aliases; titles, brands, prices and labels are literals as shown. */
export interface ThenCatalog extends PromiseLike<void> {
  and(): this;
  /** The page has no serious or critical axe violations (UI channel only). */
  isAccessible(): this;
  /** Exactly these products, in this order. */
  showsProducts(...skuAliases: string[]): this;
  showsNoProducts(): this;
  /** Each listed product shows its real, loaded photo rather than the placeholder (UI channel only). */
  showsPhotoOfEveryProduct(): this;
  hasProductCount(expectedCount: number): this;
  showsProduct(skuAlias: string, expectedTitle: string, expectedBrand: string, expectedPrice: string): this;
  /** The units in stock the catalog reports for the product (API channel only). */
  hasAvailableQuantity(skuAlias: string, expectedQuantity: number): this;
  /** The category filter's options, "All" included, in order. */
  offersCategories(...expectedCategories: string[]): this;
  hasCategorySelected(expectedCategory: string): this;
  offersBrands(...expectedBrands: string[]): this;
  hasNoBrandTicked(): this;
  hasSort(expectedSort: string): this;
  showsMessage(expectedMessage: string): this;
  offersToClearFilters(): this;
  /** The rest of the site keeps working: the acting user can still open their order history. */
  canOpenMyOrders(): this;
}
