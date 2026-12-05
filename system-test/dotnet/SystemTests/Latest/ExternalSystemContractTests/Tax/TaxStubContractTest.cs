using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Tax;

public class TaxStubContractTest : BaseTaxContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Stub;

    // The shared test has an empty Given; the stub has no tax rates of its own, so stand in for the real US rate.
    public override async Task InitializeAsync()
    {
        await base.InitializeAsync();
        (await App.Tax().ReturnsTaxRate().Country("US").TaxRate("0.09").Execute()).ShouldSucceed();
    }

    [Fact]
    public async Task ShouldBeAbleToGetConfiguredTaxRate()
    {
        await Scenario()
            .Given().Country().WithCode("LALA").WithTaxRate("0.23")
            .Then().Country("LALA")
            .HasCountry("LALA")
            .HasTaxRate("0.23");
    }
}
