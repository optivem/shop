using Dsl.Port.Given.Steps.Base;

namespace Dsl.Port.Given.Steps;

public interface IGivenProduct : IGivenStep
{
    IGivenProduct WithSku(string? sku);

    IGivenProduct WithUnitPrice(string? unitPrice);

    IGivenProduct WithTitle(string? title);

    IGivenProduct WithDescription(string? description);

    IGivenProduct WithCategory(string? category);

    IGivenProduct WithBrand(string? brand);

    IGivenProduct WithImageUrl(string? imageUrl);

    /// <summary>The units the ERP reports in stock (stub only: the real ERP's stock is read-only).</summary>
    IGivenProduct WithAvailableQuantity(int availableQuantity);
}
