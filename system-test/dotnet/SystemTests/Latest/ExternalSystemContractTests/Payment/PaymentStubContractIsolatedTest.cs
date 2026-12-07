using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Payment;

// Isolated: the stub's one payments endpoint answers one outcome at a time, so no other test may stage it meanwhile.
[Collection("Isolated")]
[Trait("Category", "isolated")]
public class PaymentStubContractIsolatedTest : BasePaymentContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Stub;
}
