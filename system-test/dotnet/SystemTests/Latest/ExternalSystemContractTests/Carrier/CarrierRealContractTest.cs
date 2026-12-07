using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Carrier;

public class CarrierRealContractTest : BaseCarrierContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Real;
}
