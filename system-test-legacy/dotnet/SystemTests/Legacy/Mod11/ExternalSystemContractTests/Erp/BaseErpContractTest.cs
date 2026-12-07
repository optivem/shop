using SystemTests.Legacy.Mod11.ExternalSystemContractTests.Base;

namespace SystemTests.Legacy.Mod11.ExternalSystemContractTests.Erp;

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
}










