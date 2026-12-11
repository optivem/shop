using System.Text.Json.Serialization;
using MyCompany.MyShop.Monolith.Core.Dtos.Json;

namespace MyCompany.MyShop.Monolith.Core.Dtos;

/// <summary>One catalog product, as served by GET /api/products and GET /api/products/{sku}.</summary>
public class ViewProductDetailsResponse
{
    public string Sku { get; set; } = null!;
    public string? Title { get; set; }
    public string? Description { get; set; }
    public string? Brand { get; set; }
    public string? Category { get; set; }
    [JsonConverter(typeof(MoneyJsonConverter))]
    public decimal Price { get; set; }
    // The shop's own URL for the product photo (GET /api/products/{sku}/image); null when the ERP has none.
    public string? ImageUrl { get; set; }
    // Units in stock, from the ERP: never negative, 0 when the ERP does not say.
    public int AvailableQuantity { get; set; }
}
