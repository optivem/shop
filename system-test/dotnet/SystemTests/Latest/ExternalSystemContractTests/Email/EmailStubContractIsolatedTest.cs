using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Email;

// Isolated: the stub's one emails endpoint answers one outcome at a time, so no other test may stage it meanwhile.
[Collection("Isolated")]
[Trait("Category", "isolated")]
public class EmailStubContractIsolatedTest : BaseEmailContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Stub;
}
