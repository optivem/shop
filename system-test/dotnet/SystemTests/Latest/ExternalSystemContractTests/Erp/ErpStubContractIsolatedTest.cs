using Dsl.Port;
using SystemTests.Latest.ExternalSystemContractTests.Base;

namespace SystemTests.Latest.ExternalSystemContractTests.Erp;

[Collection("Isolated")]
[Trait("Category", "isolated")]
public class ErpStubContractIsolatedTest : BaseExternalSystemContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Stub;

    [Fact]
    public async Task ShouldBeUnavailableWhenConfiguredUnavailable()
    {
        await Scenario()
            .Given().Products().WithProduct("BOOK-123", "12.00")
            .And().Erp().Unavailable()
            .Then().Erp()
            .IsUnavailable();
    }
}
