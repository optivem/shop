using System.Runtime.CompilerServices;

namespace Dsl.Port.Then.Steps;

public interface IThenProduct
{
    IThenProduct HasSku(string sku);

    IThenProduct HasPrice(decimal price);

    /// <summary>The ERP reports an available quantity, and it is not negative. The value itself is the ERP's (not configurable).</summary>
    IThenProduct HasAvailableQuantity();

    IThenProduct HasTitle(string title);

    IThenProduct HasDescription(string description);

    IThenProduct HasCategory(string category);

    IThenProduct HasBrand(string brand);

    IThenProduct HasImageUrl(string imageUrl);

    /// <summary>The product's image URL serves a non-empty image of this content type.</summary>
    IThenProduct HasImageOfType(string contentType);

    IThenClock Clock();

    IThenProduct Product(string skuAlias);

    IThenProducts Products();

    IThenCountry Country(string countryAlias);

    TaskAwaiter GetAwaiter();
}
