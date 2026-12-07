using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Payment;

public class PaymentRealContractTest : BasePaymentContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Real;
}
