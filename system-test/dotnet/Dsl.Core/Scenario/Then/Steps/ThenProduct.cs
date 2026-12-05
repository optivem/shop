using Driver.Port.External.Erp.Dtos;
using Dsl.Core.External.Erp.UseCases;
using Dsl.Port.Then.Steps;

namespace Dsl.Core.Scenario.Then.Steps;

public class ThenProduct : BaseThenLookup<GetProductVerification>, IThenProduct
{
    private readonly string _skuAlias;
    private GetProductResponse? _product;

    public ThenProduct(UseCaseDsl app, string skuAlias, Func<Task> prelude)
        : base(app, prelude)
    {
        _skuAlias = skuAlias;
    }

    protected override async Task<GetProductVerification> Fetch()
    {
        var result = await _app.Erp().GetProduct().Sku(_skuAlias).Execute();
        _product = result.SuccessResponse();
        return result.ShouldSucceed();
    }

    public IThenProduct HasSku(string sku)
    {
        AddVerification(v => v.Sku(sku));
        return this;
    }

    public IThenProduct HasPrice(decimal price)
    {
        AddVerification(v => v.Price(price));
        return this;
    }

    public IThenProduct HasAvailableQuantity()
    {
        AddVerification(v => v.HasAvailableQuantity());
        return this;
    }

    public IThenProduct HasTitle(string title)
    {
        AddVerification(v => v.Title(title));
        return this;
    }

    public IThenProduct HasDescription(string description)
    {
        AddVerification(v => v.Description(description));
        return this;
    }

    public IThenProduct HasCategory(string category)
    {
        AddVerification(v => v.Category(category));
        return this;
    }

    public IThenProduct HasBrand(string brand)
    {
        AddVerification(v => v.Brand(brand));
        return this;
    }

    public IThenProduct HasImageUrl(string imageUrl)
    {
        AddVerification(v => v.ImageUrl(imageUrl));
        return this;
    }

    public IThenProduct HasImageOfType(string contentType)
    {
        AddAsyncVerification(async v =>
        {
            v.HasImageUrl();
            (await _app.Erp().GetProductImage().ImageUrl(_product!.ImageUrl!).Execute())
                .ShouldSucceed()
                .ContentType(contentType)
                .NotEmpty();
        });
        return this;
    }
}
