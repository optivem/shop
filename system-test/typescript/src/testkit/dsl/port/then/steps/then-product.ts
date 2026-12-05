export interface ThenProduct extends PromiseLike<void> {
  hasSku(sku: string): this;
  hasPrice(price: string): this;
  /** The ERP reports an available quantity, and it is not negative. The value itself is the ERP's (not configurable). */
  hasAvailableQuantity(): this;
  hasTitle(title: string): this;
  hasDescription(description: string): this;
  hasCategory(category: string): this;
  hasBrand(brand: string): this;
  hasImageUrl(imageUrl: string): this;
  /** The product's image URL serves a non-empty image of this content type. */
  hasImageOfType(contentType: string): this;
}
