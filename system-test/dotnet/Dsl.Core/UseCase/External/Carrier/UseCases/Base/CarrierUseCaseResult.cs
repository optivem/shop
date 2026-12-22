using Driver.Port.External.Carrier.Dtos.Error;
using Common;
using Dsl.Core.Shared;

namespace Dsl.Core.External.Carrier.UseCases.Base;

public class CarrierUseCaseResult<TSuccessResponse, TSuccessVerification>
    : UseCaseResult<TSuccessResponse, CarrierErrorResponse, TSuccessVerification, ErrorVerification<CarrierErrorResponse>>
    where TSuccessVerification : ResponseVerification<TSuccessResponse>
{
    public CarrierUseCaseResult(
        Result<TSuccessResponse, CarrierErrorResponse> result,
        UseCaseContext context,
        Func<TSuccessResponse, UseCaseContext, TSuccessVerification> verificationFactory)
        : base(result, context, verificationFactory, (error, ctx) => new ErrorVerification<CarrierErrorResponse>(error, ctx, e => e.Message))
    {
    }
}
