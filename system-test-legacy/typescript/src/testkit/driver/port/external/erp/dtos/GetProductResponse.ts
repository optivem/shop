export interface GetProductResponse {
  sku: string;
  title: string;
  description: string;
  category: string;
  brand: string;
  imageUrl?: string;
  price: number;
  /** Stock the ERP reports; read-only, so a scenario cannot set it. */
  availableQuantity?: number;
}
