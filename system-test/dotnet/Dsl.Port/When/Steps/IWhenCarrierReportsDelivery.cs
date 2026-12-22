using Dsl.Port.When.Steps.Base;

namespace Dsl.Port.When.Steps;

public interface IWhenCarrierReportsDelivery : IWhenStep
{
    IWhenCarrierReportsDelivery WithOrderNumber(string? orderNumber);
}
