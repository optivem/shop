using Dsl.Core.Scenario;
using Dsl.Port;

namespace SystemTests.Legacy.Mod11.ExternalSystemContractTests.Clock;

public class ClockStubContractTest : BaseClockContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Stub;

    // The shared test has an empty Given; the stub has no time of its own, so stand in for the real clock's.
    public override async Task InitializeAsync()
    {
        await base.InitializeAsync();
        (await App.Clock().ReturnsTime().Time(ScenarioDefaults.DefaultTime).Execute()).ShouldSucceed();
    }
}












