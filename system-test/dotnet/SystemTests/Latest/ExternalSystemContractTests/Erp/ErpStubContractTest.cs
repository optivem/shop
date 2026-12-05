using Dsl.Port;
using Optivem.Testing;
using Xunit;

namespace SystemTests.Latest.ExternalSystemContractTests.Erp;

public class ErpStubContractTest : BaseErpContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Stub;

    [Fact]
    [Isolated("takes the shared ERP stub down; parallel runs would clash on the ERP")]
    [Trait("Category", "isolated")]
    public async Task ShouldBeUnavailableWhenConfiguredUnavailable()
    {
        await Scenario()
            .Given().Products().WithProduct("BOOK-123", 12.00m)
            .And().Erp().Unavailable()
            .Then().Erp()
            .IsUnavailable();
    }
}
