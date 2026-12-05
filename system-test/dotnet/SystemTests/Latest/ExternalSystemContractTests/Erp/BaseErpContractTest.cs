using SystemTests.Latest.ExternalSystemContractTests.Base;

namespace SystemTests.Latest.ExternalSystemContractTests.Erp;

public abstract class BaseErpContractTest : BaseExternalSystemContractTest
{
    [Fact]
    public async Task ShouldBeAbleToGetProduct()
    {
        await Scenario()
            .Given().Product().WithSku("BOOK-123").WithUnitPrice("12.00")
            .Then().Product("BOOK-123")
            .HasSku("BOOK-123")
            .HasPrice("12.00")
            .HasAvailableQuantity();
    }

    [Fact]
    public async Task ShouldBeAbleToGetProductDetails()
    {
        await Scenario()
            .Given().Product()
                .WithSku("BOOK-123")
                .WithUnitPrice("12.00")
                .WithTitle("Clean Code")
                .WithDescription("A handbook of agile software craftsmanship")
                .WithCategory("Books")
                .WithBrand("Prentice Hall")
            .Then().Product("BOOK-123")
                .HasTitle("Clean Code")
                .HasDescription("A handbook of agile software craftsmanship")
                .HasCategory("Books")
                .HasBrand("Prentice Hall");
    }

    [Fact]
    public async Task ShouldBeAbleToGetProductImageUrl()
    {
        await Scenario()
            .Given().Product().WithSku("BOOK-123").WithImageUrl("/erp/images/HP-15.jpg")
            .Then().Product("BOOK-123")
            .HasImageUrl("/erp/images/HP-15.jpg");
    }

    [Fact]
    public async Task ShouldBeAbleToGetProductImage()
    {
        await Scenario()
            .Given().Product().WithSku("BOOK-123").WithImageUrl("/erp/images/HP-15.jpg")
            .Then().Product("BOOK-123")
            .HasImageOfType("image/jpeg");
    }

    [Fact]
    public async Task ShouldBeAbleToListProducts()
    {
        await Scenario()
            .Given().Products()
                .WithProduct("BOOK-123", "12.00")
                .WithProduct("BOOK-456", "15.50")
            .Then().Products()
                .ContainsProduct("BOOK-123", "12.00")
                .ContainsProduct("BOOK-456", "15.50");
    }
}










