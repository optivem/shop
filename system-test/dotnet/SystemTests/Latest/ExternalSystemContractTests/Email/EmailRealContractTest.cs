using Dsl.Port;

namespace SystemTests.Latest.ExternalSystemContractTests.Email;

public class EmailRealContractTest : BaseEmailContractTest
{
    protected override ExternalSystemMode? FixedExternalSystemMode => ExternalSystemMode.Real;
}
