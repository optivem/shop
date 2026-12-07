using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Carrier;

// Isolated: the stub's one create-shipment endpoint answers one tracking number at a time, so no other test may stage it meanwhile.
[Collection("Isolated")]
[Trait("Category", "isolated")]
public class CarrierStubContractIsolatedTest : BaseCarrierContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Stub;
}
