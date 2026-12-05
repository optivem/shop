export interface ExtProductDetailsResponse {
  id?: string;
  sku?: string;
  title?: string;
  description?: string;
  price: number;
  category?: string;
  brand?: string;
  imageUrl?: string;
  availableQuantity?: number;
}
